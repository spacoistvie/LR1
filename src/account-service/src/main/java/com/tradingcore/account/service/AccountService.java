package com.tradingcore.account.service;

import com.tradingcore.account.exception.InsufficientFundsException;
import com.tradingcore.account.model.*;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;
import com.tradingcore.account.store.AccountStore;
import org.springframework.beans.factory.annotation.Value;

@Service
public class AccountService {

    private final AccountStore store;

    public AccountService(AccountStore store) {
        this.store = store;
    }

    @org.springframework.beans.factory.annotation.Autowired
    void seed(@Value("${trading.demo-account.enabled:true}") boolean enabled,
              @Value("${trading.demo-account.usd:10000}") BigDecimal usd,
              @Value("${trading.demo-account.btc:1.5}") BigDecimal btc) {
        if (enabled) {
            store.create(new Account(UUID.fromString("550e8400-e29b-41d4-a716-446655440000"),
                    UUID.fromString("660e8400-e29b-41d4-a716-446655440001"), usd, btc));
        }
    }

    public void putAccount(Account account) {
        store.put(account);
    }

    public AccountResponse getAccount(UUID accountId) {
        return store.withAccount(accountId, entry -> new AccountResponse(entry.account()));
    }

    public AccountResponse createAccount(CreateAccountRequest request) {
        Account account = new Account(
                UUID.randomUUID(),
                request.getUserId(),
                request.getInitialFiat(),
                request.getInitialCrypto()
        );
        store.create(account);
        return new AccountResponse(account);
    }

    public HoldResponse holdFunds(UUID accountId, HoldRequest request) {
        return store.withAccount(accountId, entry -> reserve(entry, request));
    }

    private HoldResponse reserve(AccountStore.Entry entry, HoldRequest request) {
        Account account = entry.account();
        BigDecimal amount = request.getAmount();
        Currency currency = request.getCurrency();
        HoldResponse previous = entry.holds().get(request.getOrderId());
        if (previous != null) {
            if (previous.getCurrency() != currency || previous.getHeldAmount().compareTo(amount) != 0) {
                throw new IllegalArgumentException("Order ID is already used for a different hold");
            }
            return previous;
        }

        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new IllegalArgumentException("Account is not active: " + account.getStatus());
        }

        boolean fiat = currency == Currency.USD;
        BigDecimal balance = fiat ? account.getFiatBalance() : account.getCryptoBalance();
        BigDecimal held = fiat ? account.getHeldFiat() : account.getHeldCrypto();
        BigDecimal available = balance.subtract(held);
        if (available.compareTo(amount) < 0) {
            throw new InsufficientFundsException(
                    String.format("Insufficient %s balance. Available: %s, requested: %s", currency, available, amount));
        }

        if (fiat) {
            account.setHeldFiat(held.add(amount));
        } else {
            account.setHeldCrypto(held.add(amount));
        }

        var result = new HoldResponse(account.getId(), request.getOrderId(), amount, currency, available.subtract(amount));
        entry.holds().put(request.getOrderId(), result);
        return result;
    }
}
