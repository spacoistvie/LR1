package com.tradingcore.account;

import com.tradingcore.account.exception.InsufficientFundsException;
import com.tradingcore.account.model.*;
import com.tradingcore.account.service.AccountService;
import com.tradingcore.account.store.InMemoryAccountStore;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AccountServiceTest {
    @Test
    void repeatedHoldDoesNotReduceAvailableBalanceAgain() {
        var service = new AccountService(new InMemoryAccountStore());
        var id = UUID.randomUUID();
        service.putAccount(new Account(id, UUID.randomUUID(), BigDecimal.TEN, BigDecimal.ZERO));
        var request = new HoldRequest();
        request.setOrderId(UUID.randomUUID());
        request.setAmount(new BigDecimal("7"));
        request.setCurrency(Currency.USD);

        var first = service.holdFunds(id, request);
        assertEquals(first.getRemainingBalance(), service.holdFunds(id, request).getRemainingBalance());
        assertEquals(new BigDecimal("7"), service.getAccount(id).getHeldFiat());

        request.setOrderId(UUID.randomUUID());
        assertThrows(InsufficientFundsException.class, () -> service.holdFunds(id, request));
        assertEquals(new BigDecimal("7"), service.getAccount(id).getHeldFiat());
    }
}
