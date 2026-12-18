package com.kakum.lodge;

import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.pricing.PricingPolicy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

// The lodge settings come from properties, not code: changing them needs no rebuild.
@SpringBootTest(properties = {"lodge.time-zone=Europe/London", "lodge.currency=USD"})
class LodgePropertiesTest {

    @Autowired private Clock clock;
    @Autowired private PricingPolicy pricing;

    @Test
    void timeZoneComesFromSettings() {
        assertThat(clock.getZone()).isEqualTo(ZoneId.of("Europe/London"));
    }

    @Test
    void currencyComesFromSettings() {
        Cabin cabin = new Cabin(1L, "Canopy", 2, new BigDecimal("650.00"));

        assertThat(pricing.quote(cabin, LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 11)).currency())
                .isEqualTo("USD");
    }
}
