package com.kakum.lodge.pricing;

import com.kakum.lodge.config.LodgeProperties;
import com.kakum.lodge.model.Cabin;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Currency;

import static org.assertj.core.api.Assertions.assertThat;

class FlatRatePricingPolicyTest {

    private final PricingPolicy pricing = new FlatRatePricingPolicy(
            new LodgeProperties(ZoneId.of("Africa/Accra"), Currency.getInstance("GHS"), Duration.ofHours(24)));

    @Test
    void chargesTheNightlyRateForEachNight() {
        Cabin cabin = new Cabin(2L, "Riverside", 4, new BigDecimal("900.00"));

        PriceQuote quote = pricing.quote(cabin, LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 13));

        assertThat(quote.currency()).isEqualTo("GHS");
        assertThat(quote.nights()).extracting(NightlyRate::date).containsExactly(
                LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 11), LocalDate.of(2027, 2, 12));
        assertThat(quote.total()).isEqualTo(new BigDecimal("2700.00"));
    }

    @Test
    void keepsMoneyAtTwoDecimalPlaces() {
        Cabin cabin = new Cabin(1L, "Canopy", 2, new BigDecimal("650.5"));

        PriceQuote quote = pricing.quote(cabin, LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 12));

        assertThat(quote.nights().get(0).rate()).isEqualTo(new BigDecimal("650.50"));
        assertThat(quote.total()).isEqualTo(new BigDecimal("1301.00"));
    }
}
