package com.tradingcore.account.store;

import com.tradingcore.account.exception.AccountNotFoundException;
import com.tradingcore.account.model.Account;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

@Repository
public class InMemoryAccountStore implements AccountStore {
    private final ConcurrentHashMap<UUID, Entry> accounts = new ConcurrentHashMap<>();

    @Override
    public void create(Account account) {
        accounts.putIfAbsent(account.getId(), new Entry(account, new HashMap<>()));
    }

    @Override
    public void put(Account account) {
        accounts.put(account.getId(), new Entry(account, new HashMap<>()));
    }

    @Override
    public <T> T withAccount(UUID id, Function<Entry, T> operation) {
        var result = new AtomicReference<T>();
        accounts.compute(id, (key, entry) -> {
            if (entry == null) {
                throw new AccountNotFoundException("Account not found: " + id);
            }
            result.set(operation.apply(entry));
            return entry;
        });
        return result.get();
    }
}
