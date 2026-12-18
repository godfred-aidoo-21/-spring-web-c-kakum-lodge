package com.kakum.lodge.pricing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** A per-night price breakdown and its total. Money is always BigDecimal at scale 2. */
public record PriceQuote(String currency, List<NightlyRate> nights, BigDecimal total) {

    public static final int MONEY_SCALE = 2;

    public PriceQuote {
        nights = List.copyOf(nights);
    }

    /** Builds a quote whose total is the exact sum of the nightly rates. */
    public static PriceQuote of(String currency, List<NightlyRate> nights) {
        BigDecimal total = nights.stream()
                .map(NightlyRate::rate)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        return new PriceQuote(currency, nights, total);
    }
}
