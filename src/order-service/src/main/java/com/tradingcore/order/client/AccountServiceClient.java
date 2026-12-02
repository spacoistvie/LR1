package com.tradingcore.order.client;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.UUID;
import java.util.function.Supplier;

@Component
public class AccountServiceClient {
    private final RestClient restClient;

    @Autowired
    public AccountServiceClient(@Value("${account-service.url:http://localhost:8081}") String baseUrl,
                                @Value("${account-service.connect-timeout:500ms}") Duration connectTimeout,
                                @Value("${account-service.read-timeout:1s}") Duration readTimeout) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    public AccountServiceClient(String baseUrl) {
        this(baseUrl, Duration.ofMillis(500), Duration.ofSeconds(1));
    }

    public AccountResponse getAccount(UUID accountId) {
        var account = call(() -> restClient.get().uri("/api/accounts/{accountId}", accountId)
                .retrieve().body(AccountResponse.class));
        if (!accountId.equals(account.getId()) || account.getStatus() == null) {
            throw AccountFailure.unavailable(HttpStatus.BAD_GATEWAY, "Invalid account response", null);
        }
        return account;
    }

    public HoldResponse holdFunds(UUID accountId, UUID orderId, BigDecimal amount, String currency) {
        var hold = call(() -> restClient.post().uri("/api/accounts/{accountId}/hold", accountId)
                .contentType(MediaType.APPLICATION_JSON).body(new HoldRequest(orderId, amount, currency))
                .retrieve().body(HoldResponse.class));
        if (!accountId.equals(hold.getAccountId()) || !orderId.equals(hold.getOrderId())
                || !currency.equals(hold.getCurrency()) || hold.getHeldAmount() == null
                || amount.compareTo(hold.getHeldAmount()) != 0 || hold.getRemainingBalance() == null
                || hold.getRemainingBalance().signum() < 0) {
            throw AccountFailure.unavailable(HttpStatus.BAD_GATEWAY, "Invalid reservation response", null);
        }
        return hold;
    }

    private <T> T call(Supplier<T> request) {
        try {
            T result = request.get();
            if (result == null) {
                throw AccountFailure.unavailable(HttpStatus.BAD_GATEWAY, "Empty response from account service", null);
            }
            return result;
        } catch (RestClientResponseException error) {
            int status = error.getStatusCode().value();
            if (status == 400 || status == 404) {
                ProblemDetail problem;
                try {
                    problem = error.getResponseBodyAs(ProblemDetail.class);
                } catch (RestClientException | IllegalStateException ignored) {
                    problem = null;
                }
                if (problem != null && problem.getStatus() == status && problem.getDetail() != null) {
                    throw new AccountFailure(problem, error);
                }
            }
            throw AccountFailure.unavailable(HttpStatus.BAD_GATEWAY, "Unexpected response from account service", error);
        } catch (RestClientException error) {
            for (Throwable cause = error; cause != null; cause = cause.getCause()) {
                if (cause instanceof SocketTimeoutException) {
                    throw AccountFailure.unavailable(HttpStatus.GATEWAY_TIMEOUT, "Account service timed out", error);
                }
            }
            if (error instanceof ResourceAccessException) {
                throw AccountFailure.unavailable(HttpStatus.SERVICE_UNAVAILABLE, "Account service is unavailable", error);
            }
            throw AccountFailure.unavailable(HttpStatus.BAD_GATEWAY, "Invalid response from account service", error);
        }
    }
}
