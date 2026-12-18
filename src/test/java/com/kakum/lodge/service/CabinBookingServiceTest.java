package com.kakum.lodge.service;

import com.kakum.lodge.dto.AvailabilityResponse;
import com.kakum.lodge.dto.BookingResult;
import com.kakum.lodge.dto.CabinBookingRequest;
import com.kakum.lodge.exception.BadRequestException;
import com.kakum.lodge.exception.ConflictException;
import com.kakum.lodge.exception.IdempotencyKeyReusedException;
import com.kakum.lodge.exception.NotFoundException;
import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.BookingEvent;
import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.IdempotencyRecord;
import com.kakum.lodge.pricing.NightlyRate;
import com.kakum.lodge.pricing.PriceQuote;
import com.kakum.lodge.pricing.PricingPolicy;
import com.kakum.lodge.repository.BookingRepository;
import com.kakum.lodge.repository.CabinRepository;
import com.kakum.lodge.repository.IdempotencyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CabinBookingServiceTest {

    private static final String KEY = "key-00000001";
    private static final LocalDate CHECK_IN = LocalDate.of(2027, 2, 10);
    private static final LocalDate CHECK_OUT = LocalDate.of(2027, 2, 13);
    private static final Cabin RIVERSIDE = new Cabin(2L, "Riverside", 4, new BigDecimal("900.00"));
    private static final PriceQuote QUOTE = PriceQuote.forNights("GHS", List.of(
            new NightlyRate(LocalDate.of(2027, 2, 10), new BigDecimal("900.00")),
            new NightlyRate(LocalDate.of(2027, 2, 11), new BigDecimal("900.00")),
            new NightlyRate(LocalDate.of(2027, 2, 12), new BigDecimal("900.00"))));

    @Mock private BookingRepository bookings;
    @Mock private CabinRepository cabins;
    @Mock private IdempotencyRepository idempotency;
    @Mock private BookingHistoryService history;
    @Mock private PricingPolicy pricing;

    private CabinBookingService service;

    @BeforeEach
    void setUp() {
        // "Today" is 1 January 2027 at the lodge.
        Clock clock = Clock.fixed(Instant.parse("2027-01-01T08:00:00Z"), ZoneId.of("Africa/Accra"));
        service = new CabinBookingService(bookings, cabins, idempotency, history, pricing, clock);
    }

    private static CabinBookingRequest request(int guests) {
        return new CabinBookingRequest(CHECK_IN, CHECK_OUT, guests, "Ama Mensah", "0244000111");
    }

    /** Stubs everything a first-time, conflict-free booking of cabin 2 needs. The saved booking gets id 3. */
    private void givenCabin2IsFree() {
        when(idempotency.findByKey(KEY)).thenReturn(Optional.empty());
        when(cabins.findById(2L)).thenReturn(Optional.of(RIVERSIDE));
        when(pricing.quote(RIVERSIDE, CHECK_IN, CHECK_OUT)).thenReturn(QUOTE);
        when(bookings.findByCabinId(2L)).thenReturn(List.of());
        when(bookings.save(any(Booking.class))).thenAnswer(call -> withId(call.getArgument(0), 3L));
    }

    private static Booking withId(Booking b, Long id) {
        return new Booking(id, b.getCabinId(), b.getCheckIn(), b.getCheckOut(),
                b.getGuests(), b.getGuestName(), b.getPhone(), b.getPrice());
    }

    /** Books once and returns the idempotency record the service stored. */
    private IdempotencyRecord bookOnceAndCaptureRecord() {
        givenCabin2IsFree();
        service.book(2L, KEY, request(3));
        ArgumentCaptor<IdempotencyRecord> stored = ArgumentCaptor.forClass(IdempotencyRecord.class);
        verify(idempotency).save(stored.capture());
        return stored.getValue();
    }

    // --- Happy path ---

    @Test
    void savesTheBookingThenItsHistoryThenTheKey() {
        givenCabin2IsFree();

        BookingResult result = service.book(2L, KEY, request(3));

        assertThat(result.replayed()).isFalse();
        assertThat(result.booking().id()).isEqualTo(3L);
        assertThat(result.booking().price().total()).isEqualByComparingTo("2700.00");

        InOrder inOrder = inOrder(bookings, history, idempotency);
        inOrder.verify(bookings).save(any(Booking.class));
        inOrder.verify(history).record(any(Booking.class), eq(BookingEvent.Type.CREATED), eq(BookingEvent.Source.GUEST_API));
        inOrder.verify(idempotency).save(argThat(r -> r.key().equals(KEY) && r.booking().getId().equals(3L)));
    }

    // --- Retry safety ---

    @Test
    void sameKeyAndSameRequestIsReplayedWithoutSavingAgain() {
        IdempotencyRecord stored = bookOnceAndCaptureRecord();
        when(idempotency.findByKey(KEY)).thenReturn(Optional.of(stored));

        BookingResult retry = service.book(2L, KEY, request(3));

        assertThat(retry.replayed()).isTrue();
        assertThat(retry.booking().id()).isEqualTo(3L);
        verify(bookings, times(1)).save(any());
        verify(history, times(1)).record(any(), any(), any());
    }

    @Test
    void sameKeyWithADifferentRequestIsRejected() {
        IdempotencyRecord stored = bookOnceAndCaptureRecord();
        when(idempotency.findByKey(KEY)).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.book(2L, KEY, request(2)))
                .isInstanceOf(IdempotencyKeyReusedException.class);
        verify(bookings, times(1)).save(any());
    }

    // --- Conflict ---

    @Test
    void overlappingBookingIsRejectedAndNothingIsSaved() {
        when(idempotency.findByKey(KEY)).thenReturn(Optional.empty());
        when(cabins.findById(2L)).thenReturn(Optional.of(RIVERSIDE));
        when(pricing.quote(RIVERSIDE, CHECK_IN, CHECK_OUT)).thenReturn(QUOTE);
        when(bookings.findByCabinId(2L)).thenReturn(List.of(new Booking(1L, 2L,
                LocalDate.of(2027, 2, 12), LocalDate.of(2027, 2, 15), 2, "Efua Sarpong", "0246677889")));

        assertThatThrownBy(() -> service.book(2L, KEY, request(3)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("2027-02-12 to 2027-02-15");

        verify(bookings, never()).save(any());
        verifyNoInteractions(history);
        verify(idempotency, never()).save(any());
    }

    // --- Not found and bad input ---

    @Test
    void unknownCabinIsRejected() {
        when(idempotency.findByKey(KEY)).thenReturn(Optional.empty());
        when(cabins.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.book(99L, KEY, request(3)))
                .isInstanceOf(NotFoundException.class);
        verify(bookings, never()).save(any());
    }

    @Test
    void missingKeyIsRejectedBeforeAnythingElseHappens() {
        assertThatThrownBy(() -> service.book(2L, null, request(3)))
                .isInstanceOfSatisfying(BadRequestException.class,
                        e -> assertThat(e.getFields()).containsKey("Idempotency-Key"));
        verifyNoInteractions(bookings, cabins, idempotency, history, pricing);
    }

    @Test
    void checkInInThePastIsRejected() {
        when(idempotency.findByKey(KEY)).thenReturn(Optional.empty());
        CabinBookingRequest past = new CabinBookingRequest(
                LocalDate.of(2026, 12, 30), CHECK_OUT, 3, "Ama Mensah", "0244000111");

        assertThatThrownBy(() -> service.book(2L, KEY, past))
                .isInstanceOfSatisfying(BadRequestException.class,
                        e -> assertThat(e.getFields()).containsKey("checkIn"));
        verify(bookings, never()).save(any());
    }

    @Test
    void stayLongerThan90NightsIsRejectedEvenWhenCalledDirectly() {
        when(idempotency.findByKey(KEY)).thenReturn(Optional.empty());
        CabinBookingRequest tooLong = new CabinBookingRequest(
                CHECK_IN, CHECK_IN.plusDays(91), 3, "Ama Mensah", "0244000111");

        assertThatThrownBy(() -> service.book(2L, KEY, tooLong))
                .isInstanceOfSatisfying(BadRequestException.class,
                        e -> assertThat(e.getFields()).containsKey("checkOut"));
        verifyNoInteractions(pricing);
        verify(bookings, never()).save(any());
    }

    @Test
    void moreGuestsThanTheCabinSleepsIsRejected() {
        when(idempotency.findByKey(KEY)).thenReturn(Optional.empty());
        when(cabins.findById(2L)).thenReturn(Optional.of(RIVERSIDE));

        assertThatThrownBy(() -> service.book(2L, KEY, request(5)))
                .isInstanceOfSatisfying(BadRequestException.class,
                        e -> assertThat(e.getFields()).containsKey("guests"));
        verify(bookings, never()).save(any());
    }

    // --- Availability ---

    @Test
    void freeCabinIsAvailableWithAQuote() {
        when(cabins.findById(2L)).thenReturn(Optional.of(RIVERSIDE));
        when(bookings.findByCabinId(2L)).thenReturn(List.of());
        when(pricing.quote(RIVERSIDE, CHECK_IN, CHECK_OUT)).thenReturn(QUOTE);

        AvailabilityResponse availability = service.availability(2L, CHECK_IN, CHECK_OUT);

        assertThat(availability.available()).isTrue();
        assertThat(availability.quote().total()).isEqualByComparingTo("2700.00");
    }

    @Test
    void bookedCabinShowsTheClashAndIsNotPriced() {
        when(cabins.findById(2L)).thenReturn(Optional.of(RIVERSIDE));
        when(bookings.findByCabinId(2L)).thenReturn(List.of(new Booking(1L, 2L,
                LocalDate.of(2027, 2, 12), LocalDate.of(2027, 2, 15), 2, "Efua Sarpong", "0246677889")));

        AvailabilityResponse availability = service.availability(2L, CHECK_IN, CHECK_OUT);

        assertThat(availability.available()).isFalse();
        assertThat(availability.bookedRanges()).containsExactly(
                new AvailabilityResponse.DateRange(LocalDate.of(2027, 2, 12), LocalDate.of(2027, 2, 15)));
        assertThat(availability.quote()).isNull();
        verifyNoInteractions(pricing);
    }

    @Test
    void availabilityWindowLongerThan90NightsIsRejected() {
        assertThatThrownBy(() -> service.availability(2L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 6, 1)))
                .isInstanceOfSatisfying(BadRequestException.class,
                        e -> assertThat(e.getFields()).containsKey("to"));
        verifyNoInteractions(cabins, bookings);
    }
}
