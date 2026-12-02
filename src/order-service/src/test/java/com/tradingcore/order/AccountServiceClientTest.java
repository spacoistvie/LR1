package com.tradingcore.order;

import com.sun.net.httpserver.HttpServer;
import com.tradingcore.order.client.AccountFailure;
import com.tradingcore.order.client.AccountServiceClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AccountServiceClientTest {
    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void unexpectedServerErrorIsReportedAsBadGateway() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        server.start();
        assertStatus(502, client(Duration.ofSeconds(2)));
    }

    @Test
    void stalledServerIsReportedAsTimeout() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {});
        server.start();
        assertStatus(504, client(Duration.ofMillis(250)));
    }

    @Test
    void stoppedServerIsReportedAsUnavailable() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        var client = client(Duration.ofSeconds(2));
        stopServer();
        server = null;
        assertStatus(503, client);
    }

    @Test
    void malformedReservationIsRejectedEvenWithHttp200() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, 2);
            try (var body = exchange.getResponseBody()) {
                body.write(new byte[]{'{', '}'});
            }
        });
        server.start();
        var client = client(Duration.ofSeconds(2));
        var error = assertThrows(AccountFailure.class, () -> client.holdFunds(
                UUID.randomUUID(), UUID.randomUUID(), java.math.BigDecimal.ONE, "USD"));
        assertEquals(502, error.problem().getStatus());
    }

    private AccountServiceClient client(Duration readTimeout) {
        return new AccountServiceClient("http://127.0.0.1:" + server.getAddress().getPort(),
                Duration.ofSeconds(1), readTimeout);
    }

    private void assertStatus(int status, AccountServiceClient client) {
        var failure = assertThrows(AccountFailure.class, () -> client.getAccount(UUID.randomUUID()));
        assertEquals(status, failure.problem().getStatus());
    }
}
