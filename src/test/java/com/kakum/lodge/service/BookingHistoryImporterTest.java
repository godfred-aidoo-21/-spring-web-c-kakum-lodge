package com.kakum.lodge.service;

import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.BookingEvent;
import com.kakum.lodge.repository.BookingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingHistoryImporterTest {

    private static final Booking WITH_HISTORY = new Booking(1L, 2L,
            LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 13), 3, "Efua Sarpong", "0246677889");
    private static final Booking WITHOUT_HISTORY = new Booking(2L, 1L,
            LocalDate.of(2027, 2, 20), LocalDate.of(2027, 2, 22), 2, "Kwame Owusu", "0201234567");

    @Mock private BookingRepository bookings;
    @Mock private BookingHistoryService history;

    @InjectMocks private BookingHistoryImporter importer;

    @Test
    void importsOnlyBookingsThatHaveNoHistoryYet() {
        when(bookings.findAll()).thenReturn(List.of(WITH_HISTORY, WITHOUT_HISTORY));
        when(history.hasHistory(1L)).thenReturn(true);
        when(history.hasHistory(2L)).thenReturn(false);

        importer.run(null);

        verify(history).record(WITHOUT_HISTORY, BookingEvent.Type.IMPORTED, BookingEvent.Source.SYSTEM);
        verify(history, never()).record(eq(WITH_HISTORY), any(), any());
    }
}
