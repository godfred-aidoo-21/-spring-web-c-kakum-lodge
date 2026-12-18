package com.kakum.lodge.service;

import com.kakum.lodge.dto.AvailabilityResponse;
import com.kakum.lodge.dto.BookingResult;
import com.kakum.lodge.dto.CabinBookingRequest;
import com.kakum.lodge.dto.PriceResponse;
import com.kakum.lodge.exception.BadRequestException;
import com.kakum.lodge.exception.ConflictException;
import com.kakum.lodge.exception.IdempotencyKeyReusedException;
import com.kakum.lodge.exception.NotFoundException;
import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.BookingEvent;
import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.IdempotencyRecord;
import com.kakum.lodge.pricing.PriceQuote;
import com.kakum.lodge.pricing.PricingPolicy;
import com.kakum.lodge.repository.BookingRepository;
import com.kakum.lodge.repository.CabinRepository;
import com.kakum.lodge.repository.IdempotencyRepository;
import com.kakum.lodge.validation.MaxStay;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** The guest booking feature: retry-safe, conflict-checked booking, and availability. */
@Service
public class CabinBookingService {

    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    private static final Pattern KEY_FORMAT = Pattern.compile("[A-Za-z0-9-]{8,64}");
    private static final int KEY_LOCK_STRIPES = 256;

    private final BookingRepository bookings;
    private final CabinRepository cabins;
    private final IdempotencyRepository idempotency;
    private final BookingHistoryService history;
    private final PricingPolicy pricing;
    private final Clock clock;

    // Keys share a fixed set of locks, so memory never grows with the number of keys.
    // There is one lock per cabin, and the number of cabins is small.
    private final Object[] keyLocks = newLocks(KEY_LOCK_STRIPES);
    private final Map<Long, Object> cabinLocks = new ConcurrentHashMap<>();

    public CabinBookingService(BookingRepository bookings, CabinRepository cabins,
                               IdempotencyRepository idempotency, BookingHistoryService history,
                               PricingPolicy pricing, Clock clock) {
        this.bookings = bookings;
        this.cabins = cabins;
        this.idempotency = idempotency;
        this.history = history;
        this.pricing = pricing;
        this.clock = clock;
    }

    public BookingResult book(Long cabinId, String idempotencyKey, CabinBookingRequest request) {
        checkKeyFormat(idempotencyKey);
        String fingerprint = fingerprint(cabinId, request);

        // The key lock stops the same request from being processed twice at once.
        synchronized (keyLockFor(idempotencyKey)) {
            Optional<IdempotencyRecord> previous = idempotency.findByKey(idempotencyKey);
            if (previous.isPresent()) {
                return replay(previous.get(), fingerprint);
            }

            checkDates(request.checkIn(), request.checkOut(), "checkIn", "checkOut");
            Cabin cabin = findCabin(cabinId);
            checkGuests(request.guests(), cabin);
            PriceQuote price = pricing.quote(cabin, request.checkIn(), request.checkOut());

            // The cabin lock stops two different requests from booking overlapping dates.
            synchronized (cabinLockFor(cabinId)) {
                rejectOverlap(cabinId, request.checkIn(), request.checkOut());
                Booking saved = commit(idempotencyKey, fingerprint, newBooking(cabinId, request, price));
                return new BookingResult(BookingMapper.toBookingResponse(saved), false);
            }
        }
    }

    public AvailabilityResponse availability(Long cabinId, LocalDate from, LocalDate to) {
        checkDates(from, to, "from", "to");
        Cabin cabin = findCabin(cabinId);

        List<AvailabilityResponse.DateRange> bookedRanges = bookings.findByCabinId(cabinId).stream()
                .filter(booking -> booking.overlaps(from, to))
                .sorted(Comparator.comparing(Booking::getCheckIn))
                .map(booking -> new AvailabilityResponse.DateRange(booking.getCheckIn(), booking.getCheckOut()))
                .toList();

        boolean available = bookedRanges.isEmpty();
        PriceResponse quote = available ? BookingMapper.toPriceResponse(pricing.quote(cabin, from, to)) : null;
        return new AvailabilityResponse(cabinId, from, to, available, bookedRanges, quote);
    }

    /** Saves the booking, its CREATED event and the idempotency record together, after every check has passed. */
    private Booking commit(String idempotencyKey, String fingerprint, Booking booking) {
        Booking saved = bookings.save(booking);
        history.record(saved, BookingEvent.Type.CREATED, BookingEvent.Source.GUEST_API);
        idempotency.save(new IdempotencyRecord(idempotencyKey, fingerprint, saved));
        return saved;
    }

    private BookingResult replay(IdempotencyRecord previous, String fingerprint) {
        if (!previous.fingerprint().equals(fingerprint)) {
            throw new IdempotencyKeyReusedException(IDEMPOTENCY_KEY + " was already used for a different booking request");
        }
        return new BookingResult(BookingMapper.toBookingResponse(previous.booking()), true);
    }

    private void checkKeyFormat(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw BadRequestException.forField(IDEMPOTENCY_KEY, "is required");
        }
        if (!KEY_FORMAT.matcher(idempotencyKey).matches()) {
            throw BadRequestException.forField(IDEMPOTENCY_KEY, "must be 8 to 64 letters, digits or '-'");
        }
    }

    /** Also enforced on the request DTO; checked here too so any caller of the service is protected. */
    private void checkDates(LocalDate start, LocalDate end, String startField, String endField) {
        LocalDate today = LocalDate.now(clock);
        if (start.isBefore(today)) {
            throw BadRequestException.forField(startField, "must be today or later");
        }
        if (!end.isAfter(start)) {
            throw BadRequestException.forField(endField, "must be after " + startField);
        }
        if (ChronoUnit.DAYS.between(start, end) > MaxStay.MAX_NIGHTS) {
            throw BadRequestException.forField(endField, "must be at most " + MaxStay.MAX_NIGHTS + " nights after " + startField);
        }
    }

    private static void checkGuests(int guests, Cabin cabin) {
        if (guests > cabin.getSleeps()) {
            throw BadRequestException.forField("guests", "must not exceed the cabin's capacity of " + cabin.getSleeps());
        }
    }

    private void rejectOverlap(Long cabinId, LocalDate checkIn, LocalDate checkOut) {
        for (Booking existing : bookings.findByCabinId(cabinId)) {
            if (existing.overlaps(checkIn, checkOut)) {
                throw new ConflictException("Cabin " + cabinId + " is already booked from "
                        + existing.getCheckIn() + " to " + existing.getCheckOut());
            }
        }
    }

    private Cabin findCabin(Long cabinId) {
        return cabins.findById(cabinId)
                .orElseThrow(() -> new NotFoundException("Cabin " + cabinId + " not found"));
    }

    private static Booking newBooking(Long cabinId, CabinBookingRequest request, PriceQuote price) {
        return new Booking(null, cabinId, request.checkIn(), request.checkOut(), request.guests(),
                request.guestName().strip(), request.phone().strip(), price);
    }

    /**
     * A SHA-256 hash of the request's data, not its raw JSON,
     * so field order and extra spaces don't make a retry look like a different request.
     */
    private static String fingerprint(Long cabinId, CabinBookingRequest request) {
        String canonical = String.join("|",
                String.valueOf(cabinId),
                request.checkIn().toString(),
                request.checkOut().toString(),
                String.valueOf(request.guests()),
                request.guestName().strip(),
                request.phone().replaceAll("[\\s-]", ""));
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private Object keyLockFor(String idempotencyKey) {
        return keyLocks[Math.floorMod(idempotencyKey.hashCode(), keyLocks.length)];
    }

    private Object cabinLockFor(Long cabinId) {
        return cabinLocks.computeIfAbsent(cabinId, id -> new Object());
    }

    private static Object[] newLocks(int count) {
        Object[] locks = new Object[count];
        for (int i = 0; i < count; i++) {
            locks[i] = new Object();
        }
        return locks;
    }
}
