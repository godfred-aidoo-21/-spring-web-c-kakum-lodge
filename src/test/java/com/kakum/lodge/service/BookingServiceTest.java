package com.kakum.lodge.service;

import com.kakum.lodge.dto.BookingRequest;
import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.BookingEvent;
import com.kakum.lodge.pricing.NightlyRate;
import com.kakum.lodge.pricing.PriceQuote;
import com.kakum.lodge.repository.BookingRepository;
import com.kakum.lodge.repository.CabinRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// The front-desk service: its responses are unchanged, but every change now lands in the history.
@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    private static final PriceQuote AGREED_PRICE = PriceQuote.forNights("GHS",
            List.of(new NightlyRate(LocalDate.of(2027, 2, 10), new BigDecimal("900.00"))));
    private static final Booking GUEST_BOOKING = new Booking(3L, 2L,
            LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 11), 3, "Ama Mensah", "0244000111", AGREED_PRICE);

    @Mock private BookingRepository bookings;
    @Mock private CabinRepository cabins;
    @Mock private BookingHistoryService history;

    private BookingService service;

    @BeforeEach
    void setUp() {
        service = new BookingService(bookings, cabins, history);
    }

    private static BookingRequest request(LocalDate checkIn, LocalDate checkOut, int guests) {
        return new BookingRequest(2L, checkIn, checkOut, guests, "Ama Mensah", "0244000111");
    }

    private Booking savedBooking() {
        ArgumentCaptor<Booking> saved = ArgumentCaptor.forClass(Booking.class);
        verify(bookings).save(saved.capture());
        return saved.getValue();
    }

    @Test
    void createIsRecordedAsAFrontDeskEvent() {
        when(cabins.existsById(2L)).thenReturn(true);
        when(bookings.save(any(Booking.class))).thenReturn(GUEST_BOOKING);

        service.create(request(LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 11), 3));

        verify(history).record(GUEST_BOOKING, BookingEvent.Type.CREATED, BookingEvent.Source.FRONT_DESK);
    }

    @Test
    void updateWithTheSameStayKeepsTheAgreedPrice() {
        when(bookings.findById(3L)).thenReturn(Optional.of(GUEST_BOOKING));
        when(cabins.existsById(2L)).thenReturn(true);
        when(bookings.save(any(Booking.class))).thenAnswer(call -> call.getArgument(0));

        service.update(3L, request(LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 11), 2));   // only guests change

        assertThat(savedBooking().getPrice()).isEqualTo(AGREED_PRICE);
        verify(history).record(any(Booking.class), eq(BookingEvent.Type.UPDATED), eq(BookingEvent.Source.FRONT_DESK));
    }

    @Test
    void updateThatMovesTheDatesDropsTheAgreedPrice() {
        when(bookings.findById(3L)).thenReturn(Optional.of(GUEST_BOOKING));
        when(cabins.existsById(2L)).thenReturn(true);
        when(bookings.save(any(Booking.class))).thenAnswer(call -> call.getArgument(0));

        service.update(3L, request(LocalDate.of(2027, 2, 20), LocalDate.of(2027, 2, 21), 3));

        assertThat(savedBooking().getPrice()).isNull();
    }

    @Test
    void deleteIsRecordedWithTheBookingAsItWas() {
        when(bookings.findById(3L)).thenReturn(Optional.of(GUEST_BOOKING));

        service.delete(3L);

        verify(bookings).deleteById(3L);
        verify(history).record(GUEST_BOOKING, BookingEvent.Type.CANCELLED, BookingEvent.Source.FRONT_DESK);
    }
}
