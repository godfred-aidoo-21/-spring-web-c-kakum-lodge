package com.kakum.lodge.pricing;

import com.kakum.lodge.model.Cabin;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/** Today's pricing: every night costs the cabin's nightly rate. */
@Component
public class FlatRatePricingPolicy implements PricingPolicy {

    static final String CURRENCY = "GHS";

    @Override
    public PriceQuote quote(Cabin cabin, LocalDate checkIn, LocalDate checkOut) {
        BigDecimal rate = cabin.getNightlyRate().setScale(PriceQuote.MONEY_SCALE, RoundingMode.HALF_UP);
        List<NightlyRate> nights = checkIn.datesUntil(checkOut)
                .map(date -> new NightlyRate(date, rate))
                .toList();
        return PriceQuote.of(CURRENCY, nights);
    }
}
