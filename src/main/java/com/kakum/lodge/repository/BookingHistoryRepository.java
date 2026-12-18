package com.kakum.lodge.repository;

import com.kakum.lodge.model.BookingEvent;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/** Append-only: events can be added and read, but never changed or removed. */
@Repository
public class BookingHistoryRepository {

    private final List<BookingEvent> events = new CopyOnWriteArrayList<>();
    private final AtomicLong sequence = new AtomicLong();

    public BookingEvent append(BookingEvent event) {
        BookingEvent saved = new BookingEvent(
                sequence.incrementAndGet(),
                event.bookingId(),
                event.type(),
                event.source(),
                event.occurredAt(),
                event.snapshot());
        events.add(saved);
        return saved;
    }

    /** Oldest first. */
    public List<BookingEvent> findByBookingId(Long bookingId) {
        return events.stream()
                .filter(event -> event.bookingId().equals(bookingId))
                .toList();
    }
}
