package com.kakum.lodge.dto;

import java.time.LocalDate;
import java.util.List;

/** {@code quote} is only filled when the cabin is available. */
public record AvailabilityResponse(
        Long cabinId,
        LocalDate from,
        LocalDate to,
        boolean available,
        List<DateRange> bookedRanges,
        PriceResponse quote) {

    public record DateRange(LocalDate checkIn, LocalDate checkOut) {
    }
}
