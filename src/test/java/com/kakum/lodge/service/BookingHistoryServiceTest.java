package com.kakum.lodge.service;

import com.kakum.lodge.dto.BookingEventResponse;
import com.kakum.lodge.exception.NotFoundException;
import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.BookingEvent;
import com.kakum.lodge.repository.BookingHistoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingHistoryServiceTest {

    private static final Instant NOW = Instant.parse("2027-01-01T08:00:00Z");
    private static final Booking BOOKING = new Booking(3L, 2L,
            LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 13), 3, "Ama Mensah", "0244000111");

    @Mock private BookingHistoryRepository repository;

    private BookingHistoryService service;

    @BeforeEach
    void setUp() {
        service = new BookingHistoryService(repository, Clock.fixed(NOW, ZoneId.of("Africa/Accra")));
    }

    @Test
    void recordsAnEventWithASnapshotAndTheCurrentTime() {
        service.record(BOOKING, BookingEvent.Type.CREATED, BookingEvent.Source.GUEST_API);

        ArgumentCaptor<BookingEvent> appended = ArgumentCaptor.forClass(BookingEvent.class);
        verify(repository).append(appended.capture());
        BookingEvent event = appended.getValue();
        assertThat(event.bookingId()).isEqualTo(3L);
        assertThat(event.type()).isEqualTo(BookingEvent.Type.CREATED);
        assertThat(event.source()).isEqualTo(BookingEvent.Source.GUEST_API);
        assertThat(event.occurredAt()).isEqualTo(NOW);
        assertThat(event.snapshot()).isSameAs(BOOKING);
    }

    @Test
    void returnsTheHistoryOldestFirst() {
        when(repository.findByBookingId(3L)).thenReturn(List.of(
                new BookingEvent(1L, 3L, BookingEvent.Type.CREATED, BookingEvent.Source.GUEST_API, NOW, BOOKING),
                new BookingEvent(2L, 3L, BookingEvent.Type.CANCELLED, BookingEvent.Source.FRONT_DESK, NOW, BOOKING)));

        List<BookingEventResponse> history = service.historyOf(3L);

        assertThat(history).extracting(BookingEventResponse::type)
                .containsExactly(BookingEvent.Type.CREATED, BookingEvent.Type.CANCELLED);
        assertThat(history.get(0).booking().guestName()).isEqualTo("Ama Mensah");
    }

    @Test
    void bookingThatNeverExistedHasNoHistory() {
        when(repository.findByBookingId(99L)).thenReturn(List.of());

        assertThatThrownBy(() -> service.historyOf(99L)).isInstanceOf(NotFoundException.class);
    }
}
