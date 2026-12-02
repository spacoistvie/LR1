package com.tradingcore.order.store;

import com.tradingcore.order.model.Order;
import com.tradingcore.order.model.OrderResponse;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderStore {
    record Reservation(BigDecimal amount, String currency) {}
    record Key(UUID accountId, String requestKey) {}
    record Rejection(int status, String title, URI type, String detail) {}
    record Attempt(Key key, Order order, Reservation reservation, boolean acquired, Rejection rejection) {}

    /** Atomically register an operation or claim an existing pending operation. */
    Attempt begin(Key key, Order candidate, Reservation reservation);
    List<Attempt> claimRecoverable(int limit);
    void finish(Attempt attempt, Rejection rejection, boolean accepted);
    Optional<OrderResponse> find(UUID orderId);
    List<OrderResponse> findByAccount(UUID accountId);
}
