package com.tradingcore.account.model;

import java.math.BigDecimal;
import java.util.UUID;

public class Account {
    private UUID id;
    private UUID userId;
    private AccountStatus status;
    private BigDecimal fiatBalance;
    private BigDecimal cryptoBalance;
    private BigDecimal heldFiat;
    private BigDecimal heldCrypto;

    public Account() {}

    public Account(UUID id, UUID userId, BigDecimal fiatBalance, BigDecimal cryptoBalance) {
        this.id = id;
        this.userId = userId;
        this.status = AccountStatus.ACTIVE;
        this.fiatBalance = fiatBalance != null ? fiatBalance : BigDecimal.ZERO;
        this.cryptoBalance = cryptoBalance != null ? cryptoBalance : BigDecimal.ZERO;
        this.heldFiat = BigDecimal.ZERO;
        this.heldCrypto = BigDecimal.ZERO;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public AccountStatus getStatus() { return status; }
    public void setStatus(AccountStatus status) { this.status = status; }
    public BigDecimal getFiatBalance() { return fiatBalance; }
    public void setFiatBalance(BigDecimal fiatBalance) { this.fiatBalance = fiatBalance; }
    public BigDecimal getCryptoBalance() { return cryptoBalance; }
    public void setCryptoBalance(BigDecimal cryptoBalance) { this.cryptoBalance = cryptoBalance; }
    public BigDecimal getHeldFiat() { return heldFiat; }
    public void setHeldFiat(BigDecimal heldFiat) { this.heldFiat = heldFiat; }
    public BigDecimal getHeldCrypto() { return heldCrypto; }
    public void setHeldCrypto(BigDecimal heldCrypto) { this.heldCrypto = heldCrypto; }
}
