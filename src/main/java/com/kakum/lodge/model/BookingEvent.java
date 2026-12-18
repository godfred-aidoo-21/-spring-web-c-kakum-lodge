package com.kakum.lodge.model;

import java.time.Instant;

/** One entry in a booking's history, with the booking exactly as it was at that moment. */
public record BookingEvent(
        Long id,
        Long bookingId,
        Type type,
        Source source,
        Instant occurredAt,
        Booking snapshot) {

    public enum Type { IMPORTED, CREATED, UPDATED, CANCELLED }

    public enum Source { SYSTEM, GUEST_API, FRONT_DESK }
}
