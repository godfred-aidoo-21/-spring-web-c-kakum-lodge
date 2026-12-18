package com.kakum.lodge.pricing;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** The lodge's rounding rule for money in one place. */
public final class Money {

    private static final int DECIMAL_PLACES = 2;

    private Money() {
    }

    public static BigDecimal round(BigDecimal amount) {
        return amount.setScale(DECIMAL_PLACES, RoundingMode.HALF_UP);
    }
}
