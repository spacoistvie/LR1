package com.tradingcore.order;

import au.com.dius.pact.consumer.MockServer;
import au.com.dius.pact.consumer.dsl.PactDslJsonBody;
import au.com.dius.pact.consumer.dsl.PactDslWithProvider;
import au.com.dius.pact.consumer.junit5.PactConsumerTestExt;
import au.com.dius.pact.consumer.junit5.PactTestFor;
import au.com.dius.pact.core.model.RequestResponsePact;
import au.com.dius.pact.core.model.annotations.Pact;
import au.com.dius.pact.core.model.PactSpecVersion;
import com.tradingcore.order.client.AccountServiceClient;
import com.tradingcore.order.client.AccountFailure;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(PactConsumerTestExt.class)
@PactTestFor(providerName = "account-service", pactVersion = PactSpecVersion.V3)
public class AccountServicePactConsumerTest {

    private static final UUID ACCOUNT_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
    private static final UUID USER_ID = UUID.fromString("660e8400-e29b-41d4-a716-446655440001");
    private static final UUID ORDER_ID = UUID.fromString("770e8400-e29b-41d4-a716-446655440002");

    @Pact(provider = "account-service", consumer = "order-service")
    public RequestResponsePact getAccountExists(PactDslWithProvider builder) {
        return builder
                .given("account exists", Map.of("accountId", ACCOUNT_ID.toString()))
                .uponReceiving("a request to get an existing account")
                .path("/api/accounts/" + ACCOUNT_ID)
                .method("GET")
                .willRespondWith()
                .status(200)
                .headers(Map.of("Content-Type", "application/json"))
                .body(new PactDslJsonBody()
                        .uuid("id", ACCOUNT_ID)
                        .uuid("userId", USER_ID)
                        .stringValue("status", "ACTIVE")
                        .numberType("fiatBalance", 10000)
                        .decimalType("cryptoBalance", 1.5)
                        .numberType("heldFiat", 0)
                        .numberType("heldCrypto", 0))
                .toPact();
    }

    @Pact(provider = "account-service", consumer = "order-service")
    public RequestResponsePact holdFundsSuccessfully(PactDslWithProvider builder) {
        return builder
                .given("account exists with sufficient balance", Map.of("accountId", ACCOUNT_ID.toString()))
                .uponReceiving("a request to hold funds")
                .path("/api/accounts/" + ACCOUNT_ID + "/hold")
                .method("POST")
                .headers(Map.of("Content-Type", "application/json"))
                .body(new PactDslJsonBody()
                        .uuid("orderId", ORDER_ID)
                        .numberValue("amount", 500)
                        .stringValue("currency", "USD"))
                .willRespondWith()
                .status(200)
                .headers(Map.of("Content-Type", "application/json"))
                .body(new PactDslJsonBody()
                        .uuid("accountId", ACCOUNT_ID)
                        .uuid("orderId", ORDER_ID)
                        .numberType("heldAmount", 500)
                        .stringValue("currency", "USD")
                        .numberType("remainingBalance", 9500))
                .toPact();
    }

    @Pact(provider = "account-service", consumer = "order-service")
    public RequestResponsePact holdFundsRejected(PactDslWithProvider builder) {
        String path = "/api/accounts/" + ACCOUNT_ID + "/hold";
        return builder
                .given("account exists with insufficient balance", Map.of("accountId", ACCOUNT_ID.toString()))
                .uponReceiving("a request to hold more than the available balance")
                .path(path)
                .method("POST")
                .headers(Map.of("Content-Type", "application/json"))
                .body(new PactDslJsonBody().uuid("orderId", ORDER_ID)
                        .numberValue("amount", 500).stringValue("currency", "USD"))
                .willRespondWith()
                .status(400)
                .headers(Map.of("Content-Type", "application/problem+json"))
                .body(new PactDslJsonBody()
                        .stringValue("type", "https://tradingcore.io/errors/insufficient-funds")
                        .stringValue("title", "Insufficient Funds")
                        .numberValue("status", 400)
                        .stringMatcher("detail", "Insufficient USD balance.*", "Insufficient USD balance")
                        .stringValue("instance", path))
                .toPact();
    }

    @Pact(provider = "account-service", consumer = "order-service")
    public RequestResponsePact accountNotFound(PactDslWithProvider builder) {
        String path = "/api/accounts/" + new UUID(0, 0);
        return builder.uponReceiving("a request for a missing account")
                .path(path).method("GET").willRespondWith().status(404)
                .headers(Map.of("Content-Type", "application/problem+json"))
                .body(new PactDslJsonBody()
                        .stringValue("type", "https://tradingcore.io/errors/not-found")
                        .stringValue("title", "Not Found")
                        .numberValue("status", 404)
                        .stringMatcher("detail", "Account not found:.*", "Account not found: missing")
                        .stringValue("instance", path))
                .toPact();
    }

    @Test
    @PactTestFor(pactMethod = "accountNotFound")
    void testAccountNotFound(MockServer mockServer) {
        var client = new AccountServiceClient(mockServer.getUrl());
        var failure = assertThrows(AccountFailure.class, () -> client.getAccount(new UUID(0, 0)));
        assertEquals(404, failure.problem().getStatus());
        assertTrue(failure.problem().getDetail().startsWith("Account not found:"));
    }

    @Test
    @PactTestFor(pactMethod = "holdFundsRejected")
    void testHoldFundsRejected(MockServer mockServer) {
        var client = new AccountServiceClient(mockServer.getUrl());
        var failure = assertThrows(AccountFailure.class,
                () -> client.holdFunds(ACCOUNT_ID, ORDER_ID, new BigDecimal("500"), "USD"));

        assertEquals(400, failure.problem().getStatus());
        assertEquals("https://tradingcore.io/errors/insufficient-funds", failure.problem().getType().toString());
    }

    @Test
    @PactTestFor(pactMethod = "getAccountExists")
    void testGetAccountExists(MockServer mockServer) {
        var response = new AccountServiceClient(mockServer.getUrl()).getAccount(ACCOUNT_ID);

        assertNotNull(response);
        assertEquals(ACCOUNT_ID, response.getId());
        assertEquals("ACTIVE", response.getStatus());
    }

    @Test
    @PactTestFor(pactMethod = "holdFundsSuccessfully")
    void testHoldFundsSuccessfully(MockServer mockServer) {
        var response = new AccountServiceClient(mockServer.getUrl())
                .holdFunds(ACCOUNT_ID, ORDER_ID, new BigDecimal("500"), "USD");

        assertNotNull(response);
        assertEquals(ACCOUNT_ID, response.getAccountId());
        assertEquals(ORDER_ID, response.getOrderId());
        assertEquals("USD", response.getCurrency());
        assertEquals(0, new BigDecimal("500").compareTo(response.getHeldAmount()));
    }
}
