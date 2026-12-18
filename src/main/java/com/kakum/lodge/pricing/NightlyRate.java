package com.kakum.lodge.pricing;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The rate for the night that starts on {@code date}. */
public record NightlyRate(LocalDate date, BigDecimal rate) {
}
