package com.kakum.lodge.service;

import com.kakum.lodge.dto.CabinBookingResponse;
import com.kakum.lodge.dto.PriceResponse;
import com.kakum.lodge.model.Booking;
import com.kakum.lodge.pricing.PriceQuote;

import java.util.List;

/** Turns model objects into response DTOs, so entities never reach the controllers. */
final class BookingMapper {

    private BookingMapper() {
    }

    static CabinBookingResponse toBookingResponse(Booking booking) {
        return new CabinBookingResponse(
                booking.getId(),
                booking.getCabinId(),
                booking.getCheckIn(),
                booking.getCheckOut(),
                booking.getGuests(),
                booking.getGuestName(),
                booking.getPhone(),
                toPriceResponse(booking.getPrice()));
    }

    static PriceResponse toPriceResponse(PriceQuote quote) {
        if (quote == null) {
            return null;
        }
        List<PriceResponse.Night> nights = quote.nights().stream()
                .map(night -> new PriceResponse.Night(night.date(), night.rate()))
                .toList();
        return new PriceResponse(quote.currency(), nights, quote.total());
    }
}
