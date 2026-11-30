package com.tradingcore.account.model;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public class CreateAccountRequest {
    @NotNull(message = "userId is required")
    private UUID userId;

    @NotNull(message = "initialFiat cannot be null")
    @DecimalMin(value = "0.0", message = "initialFiat must be >= 0")
    private BigDecimal initialFiat = BigDecimal.ZERO;

    @NotNull(message = "initialCrypto cannot be null")
    @DecimalMin(value = "0.0", message = "initialCrypto must be >= 0")
    private BigDecimal initialCrypto = BigDecimal.ZERO;

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public BigDecimal getInitialFiat() { return initialFiat; }
    public void setInitialFiat(BigDecimal initialFiat) { this.initialFiat = initialFiat; }
    public BigDecimal getInitialCrypto() { return initialCrypto; }
    public void setInitialCrypto(BigDecimal initialCrypto) { this.initialCrypto = initialCrypto; }
}
