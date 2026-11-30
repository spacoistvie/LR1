package com.tradingcore.order.client;

import java.math.BigDecimal;
import java.util.UUID;

public class HoldRequest {
    private UUID orderId;
    private BigDecimal amount;
    private String currency;

    public HoldRequest() {}

    public HoldRequest(UUID orderId, BigDecimal amount, String currency) {
        this.orderId = orderId;
        this.amount = amount;
        this.currency = currency;
    }

    public UUID getOrderId() { return orderId; }
    public void setOrderId(UUID orderId) { this.orderId = orderId; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
}
