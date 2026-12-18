package com.kakum.lodge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// GET /api/bookings/{id}/history: every change is recorded and survives cancellation.
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookingHistoryApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void existingBookingsStartWithAnImportedEvent() throws Exception {
        mockMvc.perform(get("/api/bookings/1/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("IMPORTED"))
                .andExpect(jsonPath("$[0].source").value("SYSTEM"))
                .andExpect(jsonPath("$[0].booking.guestName").value("Efua Sarpong"))
                .andExpect(jsonPath("$[0].booking.price").doesNotExist());
    }

    @Test
    void historyKeepsEveryChangeIncludingAfterCancellation() throws Exception {
        mockMvc.perform(post("/api/cabins/2/bookings")
                        .header("Idempotency-Key", "key-00000001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2027-02-10","checkOut":"2027-02-13","guests":3,
                                 "guestName":"Ama Mensah","phone":"0244000111"}
                                """))
                .andExpect(status().isCreated());

        // The front desk moves the stay, then cancels it.
        mockMvc.perform(put("/api/bookings/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cabinId":2,"checkIn":"2027-02-11","checkOut":"2027-02-14","guests":3,
                                 "guestName":"Ama Mensah","phone":"0244000111"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/bookings/3")).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/bookings/3")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/bookings/3/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].type").value("CREATED"))
                .andExpect(jsonPath("$[0].source").value("GUEST_API"))
                .andExpect(jsonPath("$[0].booking.price.total").value(2700.00))
                .andExpect(jsonPath("$[1].type").value("UPDATED"))
                .andExpect(jsonPath("$[1].source").value("FRONT_DESK"))
                .andExpect(jsonPath("$[1].booking.checkIn").value("2027-02-11"))
                .andExpect(jsonPath("$[2].type").value("CANCELLED"))
                .andExpect(jsonPath("$[2].source").value("FRONT_DESK"));
    }

    @Test
    void frontDeskBookingsAreRecordedToo() throws Exception {
        mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cabinId":3,"checkIn":"2027-01-08","checkOut":"2027-01-11","guests":5,
                                 "guestName":"Nana Asante","phone":"0277001122"}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/bookings/3/history"))
                .andExpect(jsonPath("$[0].type").value("CREATED"))
                .andExpect(jsonPath("$[0].source").value("FRONT_DESK"));
    }

    @Test
    void unknownBookingHasNoHistory() throws Exception {
        mockMvc.perform(get("/api/bookings/99/history"))
                .andExpect(status().isNotFound());
    }
}
