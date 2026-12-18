package com.kakum.lodge.config;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.ZoneId;
import java.util.Currency;

/**
 * Lodge settings from application.properties (prefix "lodge").
 *
 * @param timeZone          the lodge's time zone; decides what "today" is
 * @param currency          the currency prices are quoted in
 * @param idempotencyKeyTtl how long a booking's Idempotency-Key is remembered
 */
@Validated
@ConfigurationProperties(prefix = "lodge")
public record LodgeProperties(
        @NotNull ZoneId timeZone,
        @NotNull Currency currency,
        @NotNull Duration idempotencyKeyTtl) {
}
