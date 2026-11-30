package com.tradingcore.account.model;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum Currency {
    USD,
    BTC;

    @JsonCreator
    public static Currency fromJson(String value) {
        return Currency.valueOf(value);
    }
}
