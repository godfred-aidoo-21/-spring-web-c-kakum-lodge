package com.kakum.lodge.dto;

import com.kakum.lodge.model.BookingEvent;

import java.time.Instant;

public record BookingEventResponse(
        Long eventId,
        BookingEvent.Type type,
        BookingEvent.Source source,
        Instant occurredAt,
        CabinBookingResponse booking) {
}
