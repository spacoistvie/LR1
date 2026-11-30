package com.tradingcore.account.model;

import java.math.BigDecimal;
import java.util.UUID;

public class AccountResponse {
    private UUID id;
    private UUID userId;
    private AccountStatus status;
    private BigDecimal fiatBalance;
    private BigDecimal cryptoBalance;
    private BigDecimal heldFiat;
    private BigDecimal heldCrypto;

    public AccountResponse() {}

    public AccountResponse(Account account) {
        this.id = account.getId();
        this.userId = account.getUserId();
        this.status = account.getStatus();
        this.fiatBalance = account.getFiatBalance();
        this.cryptoBalance = account.getCryptoBalance();
        this.heldFiat = account.getHeldFiat();
        this.heldCrypto = account.getHeldCrypto();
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
