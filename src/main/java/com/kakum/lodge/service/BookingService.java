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
        return found.stream().map(BookingService::toResponse).toList();
    }

    public BookingResponse get(Long id) { return toResponse(find(id)); }

    public BookingResponse create(BookingRequest r) {
        checkRequest(r);
        Booking saved = bookings.save(new Booking(null, r.cabinId(), r.checkIn(), r.checkOut(),
                r.guests(), r.guestName(), r.phone()));
        history.record(saved, BookingEvent.Type.CREATED, BookingEvent.Source.FRONT_DESK);
        return toResponse(saved);
    }

    public BookingResponse update(Long id, BookingRequest r) {
        Booking existing = find(id);
        checkRequest(r);
        Booking saved = bookings.save(new Booking(id, r.cabinId(), r.checkIn(), r.checkOut(),
                r.guests(), r.guestName(), r.phone(), keptPrice(existing, r)));
        history.record(saved, BookingEvent.Type.UPDATED, BookingEvent.Source.FRONT_DESK);
        return toResponse(saved);
    }

    public void delete(Long id) {
        Booking existing = find(id);
        bookings.deleteById(id);
        history.record(existing, BookingEvent.Type.CANCELLED, BookingEvent.Source.FRONT_DESK);
    }

    /** The agreed price still applies only if the cabin and dates are unchanged. History keeps the original either way. */
    private static PriceQuote keptPrice(Booking existing, BookingRequest r) {
        boolean sameStay = existing.getCabinId().equals(r.cabinId())
                && existing.getCheckIn().equals(r.checkIn())
                && existing.getCheckOut().equals(r.checkOut());
        return sameStay ? existing.getPrice() : null;
    }

    private void checkRequest(BookingRequest r) {
        if (!cabins.existsById(r.cabinId())) {
            throw new NotFoundException("Cabin " + r.cabinId() + " not found");
        }
        if (!r.checkOut().isAfter(r.checkIn())) {
            throw new BadRequestException("Check-out must be after check-in");
        }
    }

    private Booking find(Long id) {
        return bookings.findById(id).orElseThrow(() -> new NotFoundException("Booking " + id + " not found"));
    }

    static BookingResponse toResponse(Booking b) {
        return new BookingResponse(b.getId(), b.getCabinId(), b.getCheckIn(), b.getCheckOut(),
                b.getGuests(), b.getGuestName(), b.getPhone());
    }
}
