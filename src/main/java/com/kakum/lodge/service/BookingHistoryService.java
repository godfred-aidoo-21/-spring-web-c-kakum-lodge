package com.kakum.lodge.service;

import com.kakum.lodge.dto.BookingEventResponse;
import com.kakum.lodge.exception.NotFoundException;
import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.BookingEvent;
import com.kakum.lodge.repository.BookingHistoryRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class BookingHistoryService {

    private final BookingHistoryRepository history;
    private final Clock clock;

    public BookingHistoryService(BookingHistoryRepository history, Clock clock) {
        this.history = history;
        this.clock = clock;
    }

    public void record(Booking booking, BookingEvent.Type type, BookingEvent.Source source) {
        history.append(new BookingEvent(null, booking.getId(), type, source, Instant.now(clock), booking));
    }

    public boolean hasHistory(Long bookingId) {
        return history.existsByBookingId(bookingId);
    }

    /** Every event for the booking, oldest first. Still works after the booking is cancelled. */
    public List<BookingEventResponse> historyOf(Long bookingId) {
        List<BookingEvent> events = history.findByBookingId(bookingId);
        if (events.isEmpty()) {
            throw new NotFoundException("Booking " + bookingId + " not found");
        }
        return events.stream().map(BookingHistoryService::toResponse).toList();
    }

    private static BookingEventResponse toResponse(BookingEvent event) {
        return new BookingEventResponse(
                event.id(),
                event.type(),
                event.source(),
                event.occurredAt(),
                BookingMapper.toBookingResponse(event.snapshot()));
    }
}
