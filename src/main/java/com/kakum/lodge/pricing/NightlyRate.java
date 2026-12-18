package com.kakum.lodge.pricing;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The rate charged for one night, starting on {@code date}. */
public record NightlyRate(LocalDate date, BigDecimal rate) {
}
