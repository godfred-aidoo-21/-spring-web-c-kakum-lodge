package com.kakum.lodge.repository;

import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.BookingEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BookingHistoryRepositoryTest {

    private static final Instant NOW = Instant.parse("2027-01-01T08:00:00Z");

    private final BookingHistoryRepository repository = new BookingHistoryRepository();

    private static BookingEvent event(Long bookingId, BookingEvent.Type type) {
        Booking snapshot = new Booking(bookingId, 2L,
                LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 13), 3, "Ama Mensah", "0244000111");
        return new BookingEvent(null, bookingId, type, BookingEvent.Source.GUEST_API, NOW, snapshot);
    }

    @Test
    void returnsOnlyThatBookingsEventsOldestFirst() {
        repository.append(event(3L, BookingEvent.Type.CREATED));
        repository.append(event(4L, BookingEvent.Type.CREATED));
        repository.append(event(3L, BookingEvent.Type.CANCELLED));

        List<BookingEvent> history = repository.findByBookingId(3L);

        assertThat(history).extracting(BookingEvent::type)
                .containsExactly(BookingEvent.Type.CREATED, BookingEvent.Type.CANCELLED);
        assertThat(history).extracting(BookingEvent::bookingId).containsOnly(3L);
    }

    @Test
    void knowsWhichBookingsHaveHistory() {
        repository.append(event(3L, BookingEvent.Type.CREATED));

        assertThat(repository.existsByBookingId(3L)).isTrue();
        assertThat(repository.existsByBookingId(4L)).isFalse();
        assertThat(repository.findByBookingId(4L)).isEmpty();
    }

    @Test
    void returnedHistoryCannotBeChanged() {
        repository.append(event(3L, BookingEvent.Type.CREATED));

        List<BookingEvent> history = repository.findByBookingId(3L);

        assertThatThrownBy(history::clear).isInstanceOf(UnsupportedOperationException.class);
        assertThat(repository.findByBookingId(3L)).hasSize(1);
    }
}
