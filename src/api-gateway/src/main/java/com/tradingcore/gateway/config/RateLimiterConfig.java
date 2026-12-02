package com.tradingcore.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.support.ipresolver.XForwardedRemoteAddressResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;

@Configuration
public class RateLimiterConfig {

    @Bean
    public KeyResolver ipKeyResolver(@Value("${gateway.trusted-proxy:}") String trustedProxy) {
        var forwarded = XForwardedRemoteAddressResolver.maxTrustedIndex(1);
        return exchange -> {
            InetSocketAddress peer = exchange.getRequest().getRemoteAddress();
            if (peer == null) {
                return Mono.just("unknown");
            }
            if (!trustedProxy.isBlank() && trustedProxy.equals(peer.getHostString())) {
                return Mono.just(forwarded.resolve(exchange).getHostString());
            }
            return Mono.just(peer.getHostString());
        };
    }
}
