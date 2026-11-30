package com.tradingcore.order.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class AccountServiceClient {

    private final RestClient restClient;

    public AccountServiceClient(@Value("${account-service.url:http://localhost:8081}") String baseUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    public AccountResponse getAccount(UUID accountId) {
        return restClient.get()
                .uri("/api/accounts/{accountId}", accountId)
                .retrieve()
                .body(AccountResponse.class);
    }

    public HoldResponse holdFunds(UUID accountId, UUID orderId, BigDecimal amount, String currency) {
        HoldRequest request = new HoldRequest(orderId, amount, currency);
        return restClient.post()
                .uri("/api/accounts/{accountId}/hold", accountId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(HoldResponse.class);
    }
}
