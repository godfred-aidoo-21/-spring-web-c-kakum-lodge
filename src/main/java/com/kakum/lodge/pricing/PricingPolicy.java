package com.kakum.lodge.pricing;

import com.kakum.lodge.model.Cabin;

import java.time.LocalDate;

/**
 * Decides what a stay costs, night by night. Seasonal pricing is added by providing a new
 * implementation; callers, DTOs and endpoints do not change.
 */
public interface PricingPolicy {

    PriceQuote quote(Cabin cabin, LocalDate checkIn, LocalDate checkOut);
}
