package com.tradingcore.account.model;

import java.util.UUID;
import java.util.regex.Pattern;

public final class ApiUuid {

    private static final Pattern FORMAT =
            Pattern.compile("[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}");

    private ApiUuid() {}

    public static UUID parse(String value) {
        if (!FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid UUID format");
        }
        return UUID.fromString(value);
    }
}
