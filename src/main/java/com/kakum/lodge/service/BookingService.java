package com.kakum.lodge.service;

import com.kakum.lodge.dto.BookingRequest;
import com.kakum.lodge.dto.BookingResponse;
import com.kakum.lodge.exception.BadRequestException;
import com.kakum.lodge.exception.NotFoundException;
import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.BookingEvent;
import com.kakum.lodge.pricing.PriceQuote;
import com.kakum.lodge.repository.BookingRepository;
import com.kakum.lodge.repository.CabinRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class BookingService {

    private final BookingRepository bookings;
    private final CabinRepository cabins;
    private final BookingHistoryService history;

    public BookingService(BookingRepository bookings, CabinRepository cabins, BookingHistoryService history) {
        this.bookings = bookings;
        this.cabins = cabins;
        this.history = history;
    }

    public List<BookingResponse> list(Long cabinId) {
        List<Booking> found = cabinId == null ? bookings.findAll() : bookings.findByCabinId(cabinId);
        return found.stream()
                .map(BookingService::toResponse)
                .toList();
    }

    public BookingResponse get(Long id) {
        return toResponse(find(id));
    }

    public BookingResponse create(BookingRequest request) {
        checkRequest(request);
        Booking booking = new Booking(null, request.cabinId(), request.checkIn(), request.checkOut(),
                request.guests(), request.guestName(), request.phone());
        Booking saved = bookings.save(booking);
        history.record(saved, BookingEvent.Type.CREATED, BookingEvent.Source.FRONT_DESK);
        return toResponse(saved);
    }

    public BookingResponse update(Long id, BookingRequest request) {
        Booking existing = find(id);
        checkRequest(request);
        Booking booking = new Booking(id, request.cabinId(), request.checkIn(), request.checkOut(),
                request.guests(), request.guestName(), request.phone(), keptPrice(existing, request));
        Booking saved = bookings.save(booking);
        history.record(saved, BookingEvent.Type.UPDATED, BookingEvent.Source.FRONT_DESK);
        return toResponse(saved);
    }

    public void delete(Long id) {
        Booking existing = find(id);
        bookings.deleteById(id);
        history.record(existing, BookingEvent.Type.CANCELLED, BookingEvent.Source.FRONT_DESK);
    }

    /** The agreed price still applies only if the cabin and dates are unchanged. History keeps the original either way. */
    private static PriceQuote keptPrice(Booking existing, BookingRequest request) {
        boolean sameStay = existing.getCabinId().equals(request.cabinId())
                && existing.getCheckIn().equals(request.checkIn())
                && existing.getCheckOut().equals(request.checkOut());
        return sameStay ? existing.getPrice() : null;
    }

    private void checkRequest(BookingRequest request) {
        if (!cabins.existsById(request.cabinId())) {
            throw new NotFoundException("Cabin " + request.cabinId() + " not found");
        }
        if (!request.checkOut().isAfter(request.checkIn())) {
            throw new BadRequestException("Check-out must be after check-in");
        }
    }

    private Booking find(Long id) {
        return bookings.findById(id)
                .orElseThrow(() -> new NotFoundException("Booking " + id + " not found"));
    }

    static BookingResponse toResponse(Booking booking) {
        return new BookingResponse(booking.getId(), booking.getCabinId(), booking.getCheckIn(), booking.getCheckOut(),
                booking.getGuests(), booking.getGuestName(), booking.getPhone());
    }
}
