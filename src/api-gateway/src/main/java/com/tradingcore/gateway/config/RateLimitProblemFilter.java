package com.tradingcore.gateway.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.net.URI;

@Component
class RateLimitProblemFilter implements WebFilter {

    private final ObjectMapper objectMapper;

    RateLimitProblemFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        var response = new ServerHttpResponseDecorator(exchange.getResponse()) {
            @Override
            public Mono<Void> setComplete() {
                if (isCommitted() || !HttpStatus.TOO_MANY_REQUESTS.equals(getStatusCode())) {
                    return super.setComplete();
                }

                var problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS,
                        "The request limit is 5 per second. Retry in one second.");
                problem.setType(URI.create("https://tradingcore.io/errors/rate-limit"));
                problem.setInstance(URI.create(exchange.getRequest().getURI().getRawPath()));
                getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
                getHeaders().set(HttpHeaders.RETRY_AFTER, "1");

                return Mono.fromCallable(() -> objectMapper.writeValueAsBytes(problem))
                        .flatMap(body -> super.writeWith(Mono.just(bufferFactory().wrap(body))));
            }
        };

        return chain.filter(exchange.mutate().response(response).build());
    }
}
