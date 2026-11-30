package com.tradingcore.account.model;

import java.math.BigDecimal;
import java.util.UUID;

public class HoldResponse {
    private UUID accountId;
    private UUID orderId;
    private BigDecimal heldAmount;
    private Currency currency;
    private BigDecimal remainingBalance;

    public HoldResponse() {}

    public HoldResponse(UUID accountId, UUID orderId, BigDecimal heldAmount, Currency currency, BigDecimal remainingBalance) {
        this.accountId = accountId;
        this.orderId = orderId;
        this.heldAmount = heldAmount;
        this.currency = currency;
        this.remainingBalance = remainingBalance;
    }

    public UUID getAccountId() { return accountId; }
    public void setAccountId(UUID accountId) { this.accountId = accountId; }
    public UUID getOrderId() { return orderId; }
    public void setOrderId(UUID orderId) { this.orderId = orderId; }
    public BigDecimal getHeldAmount() { return heldAmount; }
    public void setHeldAmount(BigDecimal heldAmount) { this.heldAmount = heldAmount; }
    public Currency getCurrency() { return currency; }
    public void setCurrency(Currency currency) { this.currency = currency; }
    public BigDecimal getRemainingBalance() { return remainingBalance; }
    public void setRemainingBalance(BigDecimal remainingBalance) { this.remainingBalance = remainingBalance; }
}
