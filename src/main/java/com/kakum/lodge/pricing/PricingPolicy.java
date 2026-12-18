package com.kakum.lodge.pricing;

import com.kakum.lodge.model.Cabin;

import java.time.LocalDate;

/** Works out what a stay costs. Seasonal pricing will be another implementation of this. */
public interface PricingPolicy {

    PriceQuote quote(Cabin cabin, LocalDate checkIn, LocalDate checkOut);
}
