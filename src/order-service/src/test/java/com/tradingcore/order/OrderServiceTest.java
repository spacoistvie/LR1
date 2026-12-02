package com.tradingcore.order;

import com.tradingcore.order.client.AccountFailure;
import com.tradingcore.order.client.HoldResponse;
import com.tradingcore.order.client.AccountServiceClient;
import com.tradingcore.order.model.*;
import com.tradingcore.order.service.OrderService;
import com.tradingcore.order.store.InMemoryOrderStore;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OrderServiceTest {
    private final ArrayList<UUID> holds = new ArrayList<>();
    private final OrderService service = new OrderService(new AccountServiceClient("http://localhost") {
        @Override
        public HoldResponse holdFunds(UUID account, UUID order, BigDecimal amount, String currency) {
            holds.add(order);
            if (holds.size() == 1) {
                throw AccountFailure.unavailable(HttpStatus.GATEWAY_TIMEOUT, "timeout", null);
            }
            return new HoldResponse();
        }
    }, new InMemoryOrderStore(), "BTC/USD", new BigDecimal("50000"));

    @Test
    void retriesAnAmbiguousHoldWithTheSameOrderId() {
        var request = request();
        assertThrows(AccountFailure.class, () -> service.createOrder(request, "retry"));
        assertEquals(OrderStatus.PENDING, service.getOrder(holds.getFirst()).getStatus());
        var accepted = service.createOrder(request, "retry");
        assertEquals(OrderStatus.ACCEPTED, accepted.getStatus());
        assertEquals(accepted.getId(), service.createOrder(request, "retry").getId());
        assertEquals(java.util.List.of(accepted.getId(), accepted.getId()), holds);
        request.setQuantity(new BigDecimal("2"));
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class, () -> service.createOrder(request, "retry")).getStatusCode());
    }

    @Test
    void rejectsMarketOrdersWithAPriceBeforeCallingAccounts() {
        var request = request();
        request.setPrice(BigDecimal.ONE);
        assertThrows(IllegalArgumentException.class, () -> service.createOrder(request, null));
        assertTrue(holds.isEmpty());
    }

    private CreateOrderRequest request() {
        var request = new CreateOrderRequest();
        request.setAccountId(UUID.randomUUID());
        request.setSymbol("BTC/USD");
        request.setSide(OrderSide.BUY);
        request.setType(OrderType.MARKET);
        request.setQuantity(BigDecimal.ONE);
        return request;
    }
}
