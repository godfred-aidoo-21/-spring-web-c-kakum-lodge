package com.kakum.lodge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// GET /api/cabins/{cabinId}/availability. "Today" is fixed at 2027-01-01.
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AvailabilityApiTest {

    @Autowired
    private MockMvc mockMvc;

    private ResultActions availability(long cabinId, String from, String to) throws Exception {
        return mockMvc.perform(get("/api/cabins/{cabinId}/availability", cabinId)
                .param("from", from)
                .param("to", to));
    }

    @Test
    void freeCabinIsAvailableWithAQuote() throws Exception {
        availability(2, "2027-02-10", "2027-02-13")
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.bookedRanges.length()").value(0))
                .andExpect(jsonPath("$.quote.total").value(2700.00));
    }

    @Test
    void bookedCabinShowsTheClashingDatesAndNoQuote() throws Exception {
        mockMvc.perform(post("/api/cabins/2/bookings")
                        .header("Idempotency-Key", "key-00000001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2027-02-10","checkOut":"2027-02-13","guests":3,
                                 "guestName":"Ama Mensah","phone":"0244000111"}
                                """))
                .andExpect(status().isCreated());

        availability(2, "2027-02-12", "2027-02-15")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.bookedRanges[0].checkIn").value("2027-02-10"))
                .andExpect(jsonPath("$.bookedRanges[0].checkOut").value("2027-02-13"))
                .andExpect(jsonPath("$.bookedRanges[0].guestName").doesNotExist())
                .andExpect(jsonPath("$.quote").doesNotExist());
    }

    @Test
    void toBeforeFromIsRejected() throws Exception {
        availability(2, "2027-02-13", "2027-02-10")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.to").exists());
    }

    @Test
    void fromInThePastIsRejected() throws Exception {
        availability(2, "2026-12-30", "2027-01-03")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.from").exists());
    }

    @Test
    void windowLongerThan90NightsIsRejected() throws Exception {
        availability(2, "2027-02-01", "2027-06-01")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.to").exists());
    }

    @Test
    void badlyFormattedDateIsRejected() throws Exception {
        availability(2, "abc", "2027-02-13")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.from").value("has an invalid format"));
    }

    @Test
    void missingParameterIsRejected() throws Exception {
        mockMvc.perform(get("/api/cabins/2/availability").param("from", "2027-02-10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.to").value("is required"));
    }

    @Test
    void unknownCabinIsRejectedWith404() throws Exception {
        availability(99, "2027-02-10", "2027-02-13")
                .andExpect(status().isNotFound());
    }
}
