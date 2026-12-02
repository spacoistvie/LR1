package com.tradingcore.order.store;

import com.tradingcore.order.model.Order;
import com.tradingcore.order.model.OrderResponse;
import com.tradingcore.order.model.OrderStatus;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

@Repository
public class InMemoryOrderStore implements OrderStore {
    private record Entry(Order order, Reservation reservation, boolean running,
                         Rejection rejection, Instant retryAfter) {}

    private final ConcurrentHashMap<Key, Entry> entries = new ConcurrentHashMap<>();

    @Override
    public Attempt begin(Key key, Order candidate, Reservation reservation) {
        var result = new AtomicReference<Attempt>();
        entries.compute(key, (id, current) -> {
            if (current == null) {
                result.set(new Attempt(key, candidate, reservation, true, null));
                return new Entry(candidate, reservation, true, null, null);
            }

            var order = current.order();
            if (!sameOrder(order, candidate)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key already used with different data");
            }
            if (current.running()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Order is being processed, retry later");
            }

            boolean pending = order.getStatus() == OrderStatus.PENDING;
            result.set(new Attempt(key, order, current.reservation(), pending, current.rejection()));
            return pending ? new Entry(order, current.reservation(), true, null, null) : current;
        });
        return result.get();
    }

    @Override
    public List<Attempt> claimRecoverable(int limit) {
        var attempts = new ArrayList<Attempt>();
        var now = Instant.now();
        var due = entries.entrySet().stream()
                .filter(row -> recoverable(row.getValue(), now))
                .sorted(Comparator.comparing(row -> row.getValue().retryAfter()))
                .limit(limit).map(Map.Entry::getKey).toList();
        for (Key key : due) {
            entries.computeIfPresent(key, (id, current) -> {
                if (!recoverable(current, now)) {
                    return current;
                }
                attempts.add(new Attempt(id, current.order(), current.reservation(), true, null));
                return new Entry(current.order(), current.reservation(), true, null, null);
            });
        }
        return attempts;
    }

    @Override
    public void finish(Attempt attempt, Rejection rejection, boolean accepted) {
        entries.computeIfPresent(attempt.key(), (key, entry) -> {
            if (accepted) {
                entry.order().setStatus(OrderStatus.ACCEPTED);
            } else if (rejection != null) {
                entry.order().setStatus(OrderStatus.REJECTED);
            }
            return new Entry(entry.order(), entry.reservation(), false, rejection,
                    accepted || rejection != null ? null : Instant.now().plusSeconds(5));
        });
    }

    @Override
    public Optional<OrderResponse> find(UUID orderId) {
        return entries.values().stream().map(Entry::order)
                .filter(order -> order.getId().equals(orderId)).map(OrderResponse::new).findFirst();
    }

    @Override
    public List<OrderResponse> findByAccount(UUID accountId) {
        return entries.values().stream().map(Entry::order)
                .filter(order -> order.getAccountId().equals(accountId)).map(OrderResponse::new).toList();
    }

    private boolean recoverable(Entry entry, Instant now) {
        return !entry.running() && entry.retryAfter() != null && !entry.retryAfter().isAfter(now);
    }

    private boolean sameOrder(Order lhs, Order rhs) {
        return lhs.getSymbol().equals(rhs.getSymbol()) && lhs.getSide() == rhs.getSide()
                && lhs.getType() == rhs.getType() && equalAmount(lhs.getQuantity(), rhs.getQuantity())
                && equalAmount(lhs.getPrice(), rhs.getPrice());
    }

    private boolean equalAmount(BigDecimal lhs, BigDecimal rhs) {
        return lhs == null ? rhs == null : rhs != null && lhs.compareTo(rhs) == 0;
    }
}
