package com.kakum.lodge.repository;

import com.kakum.lodge.model.BookingEvent;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Append-only: events can be added and read, but never changed or removed.
 * Events are grouped by booking id, so reading one booking's history never scans the others.
 */
@Repository
public class BookingHistoryRepository {

    private final Map<Long, List<BookingEvent>> eventsByBooking = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    public BookingEvent append(BookingEvent event) {
        BookingEvent saved = new BookingEvent(
                sequence.incrementAndGet(),
                event.bookingId(),
                event.type(),
                event.source(),
                event.occurredAt(),
                event.snapshot());
        eventsByBooking
                .computeIfAbsent(saved.bookingId(), id -> new CopyOnWriteArrayList<>())
                .add(saved);
        return saved;
    }

    /** Oldest first. */
    public List<BookingEvent> findByBookingId(Long bookingId) {
        return List.copyOf(eventsByBooking.getOrDefault(bookingId, List.of()));
    }

    public boolean existsByBookingId(Long bookingId) {
        return eventsByBooking.containsKey(bookingId);
    }
}
