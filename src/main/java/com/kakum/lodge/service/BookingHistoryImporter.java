package com.kakum.lodge.service;

import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.BookingEvent;
import com.kakum.lodge.repository.BookingRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * At startup, gives every booking that has no history yet an IMPORTED event,
 * so its history starts somewhere. Bookings that already have history are skipped,
 * so running it again never duplicates events.
 */
@Component
public class BookingHistoryImporter implements ApplicationRunner {

    private final BookingRepository bookings;
    private final BookingHistoryService history;

    public BookingHistoryImporter(BookingRepository bookings, BookingHistoryService history) {
        this.bookings = bookings;
        this.history = history;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (Booking booking : bookings.findAll()) {
            if (!history.hasHistory(booking.getId())) {
                history.record(booking, BookingEvent.Type.IMPORTED, BookingEvent.Source.SYSTEM);
            }
        }
    }
}
