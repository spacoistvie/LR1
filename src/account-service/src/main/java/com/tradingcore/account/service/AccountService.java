package com.tradingcore.account.service;

import com.tradingcore.account.exception.AccountNotFoundException;
import com.tradingcore.account.exception.InsufficientFundsException;
import com.tradingcore.account.model.*;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AccountService {

    private final Map<UUID, Account> accounts = new ConcurrentHashMap<>();
    private final Map<HoldKey, HoldResponse> holds = new ConcurrentHashMap<>();

    private record HoldKey(UUID accountId, UUID orderId) {}

    public AccountService() {
        UUID defaultId = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
        UUID userId = UUID.fromString("660e8400-e29b-41d4-a716-446655440001");
        Account defaultAccount = new Account(defaultId, userId, new BigDecimal("10000.00"), new BigDecimal("1.5"));
        accounts.put(defaultId, defaultAccount);
    }

    public synchronized void putAccount(Account account) {
        accounts.put(account.getId(), account);
        holds.keySet().removeIf(key -> key.accountId().equals(account.getId()));
    }

    public synchronized AccountResponse getAccount(UUID accountId) {
        Account account = accounts.get(accountId);
        if (account == null) {
            throw new AccountNotFoundException("Account not found: " + accountId);
        }
        return new AccountResponse(account);
    }

    public AccountResponse createAccount(CreateAccountRequest request) {
        Account account = new Account(
                UUID.randomUUID(),
                request.getUserId(),
                request.getInitialFiat(),
                request.getInitialCrypto()
        );
        accounts.put(account.getId(), account);
        return new AccountResponse(account);
    }

    public synchronized HoldResponse holdFunds(UUID accountId, HoldRequest request) {
        Account account = accounts.get(accountId);
        if (account == null) {
            throw new AccountNotFoundException("Account not found: " + accountId);
        }

        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new IllegalArgumentException("Account is not active: " + account.getStatus());
        }

        BigDecimal amount = request.getAmount();
        Currency currency = request.getCurrency();
        var key = new HoldKey(accountId, request.getOrderId());
        HoldResponse previous = holds.get(key);
        if (previous != null) {
            if (previous.getCurrency() != currency || previous.getHeldAmount().compareTo(amount) != 0) {
                throw new IllegalArgumentException("Order ID is already used for a different hold");
            }
            return previous;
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

        var result = new HoldResponse(accountId, request.getOrderId(), amount, currency, available.subtract(amount));
        holds.put(key, result);
        return result;
    }
}
