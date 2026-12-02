package com.tradingcore.order.model;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public class CreateOrderRequest {
    @NotNull(message = "accountId is required")
    private UUID accountId;

    @NotNull(message = "symbol is required")
    private String symbol;

    @NotNull(message = "side is required")
    private OrderSide side;

    @NotNull(message = "type is required")
    private OrderType type;

    @NotNull(message = "quantity is required")
    @DecimalMin(value = "0", inclusive = false, message = "quantity must be > 0")
    private BigDecimal quantity;

    private BigDecimal price;

    public UUID getAccountId() { return accountId; }
    public void setAccountId(UUID accountId) { this.accountId = accountId; }
    public String getSymbol() { return symbol; }
    public void setSymbol(String symbol) { this.symbol = symbol; }
    public OrderSide getSide() { return side; }
    public void setSide(OrderSide side) { this.side = side; }
    public OrderType getType() { return type; }
    public void setType(OrderType type) { this.type = type; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public BigDecimal getPrice() { return price; }
    @JsonSetter(nulls = Nulls.FAIL)
    public void setPrice(BigDecimal price) { this.price = price; }
}
