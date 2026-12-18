package com.kakum.lodge.pricing;

import com.kakum.lodge.config.LodgeProperties;
import com.kakum.lodge.model.Cabin;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Today's pricing: every night costs the cabin's nightly rate. */
@Component
public class FlatRatePricingPolicy implements PricingPolicy {

    private final String currency;

    public FlatRatePricingPolicy(LodgeProperties lodge) {
        this.currency = lodge.currency().getCurrencyCode();
    }

    @Override
    public PriceQuote quote(Cabin cabin, LocalDate checkIn, LocalDate checkOut) {
        BigDecimal rate = Money.round(cabin.getNightlyRate());

        List<NightlyRate> nights = new ArrayList<>();
        for (LocalDate night = checkIn; night.isBefore(checkOut); night = night.plusDays(1)) {
            nights.add(new NightlyRate(night, rate));
        }

        return PriceQuote.forNights(currency, nights);
    }
}
