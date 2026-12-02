package com.tradingcore.gateway.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.UnknownHostException;

@Component
@Order(-2)
class GatewayProblems implements ErrorWebExceptionHandler {
    private final ObjectMapper json;

    GatewayProblems(ObjectMapper json) {
        this.json = json;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable failure) {
        var response = exchange.getResponse();
        if (response.isCommitted()) {
            return Mono.error(failure);
        }

        var status = HttpStatus.INTERNAL_SERVER_ERROR;
        if (failure instanceof ResponseStatusException error) {
            status = HttpStatus.valueOf(error.getStatusCode().value());
            response.getHeaders().putAll(error.getHeaders());
        } else {
            for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConnectException || cause instanceof UnknownHostException) {
                    status = HttpStatus.SERVICE_UNAVAILABLE;
                    break;
                }
                if (cause instanceof IOException) {
                    status = HttpStatus.BAD_GATEWAY;
                }
            }
        }
        var problem = ProblemDetail.forStatusAndDetail(status, status.getReasonPhrase());
        problem.setInstance(URI.create(exchange.getRequest().getURI().getRawPath()));
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return Mono.fromCallable(() -> json.writeValueAsBytes(problem))
                .flatMap(body -> response.writeWith(Mono.just(response.bufferFactory().wrap(body))));
    }
}
