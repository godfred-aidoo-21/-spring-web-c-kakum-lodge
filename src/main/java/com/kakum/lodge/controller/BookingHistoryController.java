package com.kakum.lodge.controller;

import com.kakum.lodge.dto.BookingEventResponse;
import com.kakum.lodge.service.BookingHistoryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/bookings/{bookingId}/history")
public class BookingHistoryController {

    private final BookingHistoryService service;

    public BookingHistoryController(BookingHistoryService service) { this.service = service; }

    @GetMapping
    public List<BookingEventResponse> history(@PathVariable Long bookingId) {
        return service.historyOf(bookingId);
    }
}
