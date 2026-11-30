package com.tradingcore.order.service;

import com.tradingcore.order.client.AccountResponse;
import com.tradingcore.order.client.AccountServiceClient;
import com.tradingcore.order.exception.OrderNotFoundException;
import com.tradingcore.order.model.*;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class OrderService {

    private final AccountServiceClient accountClient;
    private final Map<UUID, Order> orders = new ConcurrentHashMap<>();

    public OrderService(AccountServiceClient accountClient) {
        this.accountClient = accountClient;
    }

    public OrderResponse createOrder(CreateOrderRequest request) {
        if (request.getType() == OrderType.LIMIT
                && (request.getPrice() == null || request.getPrice().signum() <= 0)) {
            throw new IllegalArgumentException("Limit order requires a positive price");
        }

        AccountResponse account = accountClient.getAccount(request.getAccountId());
        if (!"ACTIVE".equals(account.getStatus())) {
            throw new IllegalArgumentException("Account is not active: " + account.getStatus());
        }

        UUID orderId = UUID.randomUUID();
        BigDecimal amount = request.getQuantity();
        String currency = "BTC";
        if (request.getSide() == OrderSide.BUY) {
            BigDecimal price = request.getType() == OrderType.LIMIT
                    ? request.getPrice()
                    : new BigDecimal("50000");
            amount = amount.multiply(price);
            currency = "USD";
        }

        accountClient.holdFunds(request.getAccountId(), orderId, amount, currency);
        Order order = new Order(
                orderId,
                request.getAccountId(),
                request.getSymbol(),
                request.getSide(),
                request.getType(),
                request.getQuantity(),
                request.getPrice()
        );
        order.setStatus(OrderStatus.ACCEPTED);
        orders.put(order.getId(), order);

        return new OrderResponse(order);
    }

    public OrderResponse getOrder(UUID orderId) {
        Order order = orders.get(orderId);
        if (order == null) {
            throw new OrderNotFoundException("Order not found: " + orderId);
        }
        return new OrderResponse(order);
    }

    public List<OrderResponse> getOrdersByAccount(UUID accountId) {
        return orders.values().stream()
                .filter(o -> o.getAccountId().equals(accountId))
                .map(OrderResponse::new)
                .toList();
    }
}
