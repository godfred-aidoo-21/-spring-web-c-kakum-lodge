package com.kakum.lodge.service;

import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.BookingEvent;
import com.kakum.lodge.repository.BookingRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * At startup, gives every booking that already exists an IMPORTED event,
 * so its history starts somewhere. We never saw these bookings being created,
 * so we don't pretend we did.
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
            history.record(booking, BookingEvent.Type.IMPORTED, BookingEvent.Source.SYSTEM);
        }
    }
}
