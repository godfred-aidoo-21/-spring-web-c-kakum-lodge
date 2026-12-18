package com.kakum.lodge;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

/** Freezes "today" at 1 January 2027 in the lodge's time zone, so date rules give the same result every run. */
@TestConfiguration
public class FixedClockConfig {

    @Bean
    @Primary
    public Clock fixedClock() {
        return Clock.fixed(Instant.parse("2027-01-01T08:00:00Z"), ZoneId.of("Africa/Accra"));
    }
}
