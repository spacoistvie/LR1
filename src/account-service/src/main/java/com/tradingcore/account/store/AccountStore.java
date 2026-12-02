package com.tradingcore.account.store;

import com.tradingcore.account.model.Account;
import com.tradingcore.account.model.HoldResponse;

import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

public interface AccountStore {
    record Entry(Account account, Map<UUID, HoldResponse> holds) {}

    void create(Account account);
    void put(Account account);

    /** Runs one atomic operation on the account and its reservations. */
    <T> T withAccount(UUID id, Function<Entry, T> operation);
}
