package com.kakum.lodge.dto;

import java.time.LocalDate;

/** A booking with its agreed price. {@code price} is null when the booking was never priced. */
public record CabinBookingResponse(
        Long id,
        Long cabinId,
        LocalDate checkIn,
        LocalDate checkOut,
        int guests,
        String guestName,
        String phone,
        PriceResponse price) {
}
