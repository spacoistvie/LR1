package com.tradingcore.order.service;

import com.tradingcore.order.client.AccountFailure;
import com.tradingcore.order.client.AccountServiceClient;
import com.tradingcore.order.exception.OrderNotFoundException;
import com.tradingcore.order.model.*;
import com.tradingcore.order.store.OrderStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class OrderService {
    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private final AccountServiceClient accountClient;
    private final OrderStore store;
    private final String symbol;
    private final String baseCurrency;
    private final String quoteCurrency;
    private final BigDecimal marketPrice;

    public OrderService(AccountServiceClient accountClient, OrderStore store,
                        @Value("${trading.symbol:BTC/USD}") String symbol,
                        @Value("${trading.market-price:50000}") BigDecimal marketPrice) {
        if (marketPrice.signum() <= 0) {
            throw new IllegalArgumentException("Trading market price must be positive");
        }
        this.accountClient = accountClient;
        this.store = store;
        var currencies = symbol.split("/", -1);
        if (currencies.length != 2 || !java.util.Set.of("BTC", "USD").contains(currencies[0])
                || !java.util.Set.of("BTC", "USD").contains(currencies[1]) || currencies[0].equals(currencies[1])) {
            throw new IllegalArgumentException("Trading symbol must contain two distinct currencies supported by Accounts");
        }
        this.symbol = symbol;
        this.baseCurrency = currencies[0];
        this.quoteCurrency = currencies[1];
        this.marketPrice = marketPrice;
    }

    public OrderResponse createOrder(CreateOrderRequest request, String idempotencyKey) {
        if (idempotencyKey != null && !idempotencyKey.matches("[A-Za-z0-9._-]{1,128}")) {
            throw new IllegalArgumentException("Invalid Idempotency-Key");
        }
        if (!symbol.equals(request.getSymbol())) {
            throw new IllegalArgumentException("Unsupported trading symbol");
        }
        if (request.getType() == OrderType.LIMIT
                && (request.getPrice() == null || request.getPrice().signum() <= 0)) {
            throw new IllegalArgumentException("Limit order requires a positive price");
        }
        if (request.getType() == OrderType.MARKET && request.getPrice() != null) {
            throw new IllegalArgumentException("Market order does not accept a price");
        }

        UUID orderId = UUID.randomUUID();
        var key = new OrderStore.Key(request.getAccountId(),
                idempotencyKey == null ? "generated:" + orderId : idempotencyKey);
        var order = new Order(orderId, request.getAccountId(), request.getSymbol(), request.getSide(),
                request.getType(), request.getQuantity(), request.getPrice());
        var attempt = store.begin(key, order, reservation(request));
        if (attempt.rejection() != null) {
            var rejection = attempt.rejection();
            var problem = ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(rejection.status()), rejection.detail());
            problem.setTitle(rejection.title());
            problem.setType(rejection.type());
            throw new AccountFailure(problem, null);
        }
        if (!attempt.acquired()) {
            return new OrderResponse(attempt.order());
        }

        return process(attempt);
    }

    @Scheduled(fixedDelayString = "${trading.recovery.delay:5000}")
    void recoverPending() {
        for (var attempt : store.claimRecoverable(4)) {
            try {
                process(attempt);
            } catch (RuntimeException error) {
                log.warn("Recovery failed for order {}", attempt.order().getId(), error);
            }
        }
    }

    private OrderResponse process(OrderStore.Attempt attempt) {
        OrderStore.Rejection rejection = null;
        boolean accepted = false;
        try {
            var hold = attempt.reservation();
            // The account service checks account status and balance as part of the hold.
            accountClient.holdFunds(attempt.order().getAccountId(), attempt.order().getId(), hold.amount(), hold.currency());
            accepted = true;
        } catch (AccountFailure failure) {
            if (failure.problem().getStatus() < 500) {
                var problem = failure.problem();
                rejection = new OrderStore.Rejection(problem.getStatus(), problem.getTitle(),
                        problem.getType(), problem.getDetail());
            } else {
                log.warn("Reservation outcome unknown for order {} (HTTP {}): {}",
                        attempt.order().getId(), failure.problem().getStatus(), failure.getMessage());
                log.debug("Account service failure", failure);
            }
            throw failure;
        } finally {
            store.finish(attempt, rejection, accepted);
        }
        return new OrderResponse(attempt.order());
    }

    private OrderStore.Reservation reservation(CreateOrderRequest request) {
        if (request.getSide() == OrderSide.SELL) {
            return new OrderStore.Reservation(request.getQuantity(), baseCurrency);
        }
        BigDecimal price = request.getType() == OrderType.LIMIT ? request.getPrice() : marketPrice;
        return new OrderStore.Reservation(request.getQuantity().multiply(price), quoteCurrency);
    }

    public OrderResponse getOrder(UUID orderId) {
        return store.find(orderId).orElseThrow(() -> new OrderNotFoundException("Order not found: " + orderId));
    }

    public List<OrderResponse> getOrdersByAccount(UUID accountId) {
        return store.findByAccount(accountId);
    }
}
