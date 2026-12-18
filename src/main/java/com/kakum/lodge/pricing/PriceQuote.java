package com.kakum.lodge.pricing;

import java.math.BigDecimal;
import java.util.List;

/** The price of a stay: one rate per night, plus the total. */
public record PriceQuote(String currency, List<NightlyRate> nights, BigDecimal total) {

    public static PriceQuote forNights(String currency, List<NightlyRate> nights) {
        return new PriceQuote(currency, List.copyOf(nights), totalOf(nights));
    }

    private static BigDecimal totalOf(List<NightlyRate> nights) {
        BigDecimal total = BigDecimal.ZERO;
        for (NightlyRate night : nights) {
            total = total.add(night.rate());
        }
        return Money.round(total);
    }
}
