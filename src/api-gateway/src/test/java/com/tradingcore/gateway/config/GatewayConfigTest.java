package com.tradingcore.gateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import java.net.InetSocketAddress;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GatewayConfigTest {

    @Test
    void forwardsOrdersAndAccountsToTheirOwnServices() throws Exception {
        var environment = new MockEnvironment();
        for (var source : new YamlPropertySourceLoader().load("gateway", new ClassPathResource("application.yml"))) {
            environment.getPropertySources().addFirst(source);
        }
        var config = Binder.get(environment);
        assertEquals("Path=/api/accounts,/api/accounts/**",
                config.bind("spring.cloud.gateway.routes[0].predicates[0]", String.class).get());
        assertEquals("Path=/api/orders,/api/orders/**",
                config.bind("spring.cloud.gateway.routes[1].predicates[0]", String.class).get());
        assertEquals("http://localhost:8081", config.bind("spring.cloud.gateway.routes[0].uri", String.class).get());
        assertEquals("http://localhost:8082", config.bind("spring.cloud.gateway.routes[1].uri", String.class).get());
    }

    @Test
    void forwardedAddressIsUsedOnlyForTheConfiguredProxy() {
        var request = MockServerHttpRequest.get("/")
                .remoteAddress(new InetSocketAddress("127.0.0.1", 1337))
                .header("X-Forwarded-For", "192.0.2.123, 198.51.100.10").build();
        var exchange = MockServerWebExchange.from(request);
        var config = new RateLimiterConfig();
        assertEquals("127.0.0.1", config.ipKeyResolver("").resolve(exchange).block());
        assertEquals("198.51.100.10", config.ipKeyResolver("127.0.0.1").resolve(exchange).block());
    }
}
