package com.kakum.lodge.pricing;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** The lodge's money rules in one place. */
public final class Money {

    public static final String CURRENCY = "GHS";
    private static final int DECIMAL_PLACES = 2;

    private Money() {
    }

    public static BigDecimal round(BigDecimal amount) {
        return amount.setScale(DECIMAL_PLACES, RoundingMode.HALF_UP);
    }
}
