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

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// POST /api/cabins/{cabinId}/bookings: happy path, every error path and retry safety.
// "Today" is fixed at 2027-01-01. Seed data: cabin 1 sleeps 2, cabin 2 sleeps 4 at 900.00 a night
// and already has booking 1 (2026-12-20 to 2026-12-23).
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class CabinBookingApiTest {

    @Autowired
    private MockMvc mockMvc;

    private static String body(String checkIn, String checkOut, int guests) {
        return """
                {"checkIn":"%s","checkOut":"%s","guests":%d,
                 "guestName":"Ama Mensah","phone":"0244000111"}
                """.formatted(checkIn, checkOut, guests);
    }

    private static final String BODY = body("2027-02-10", "2027-02-13", 3);

    private ResultActions book(long cabinId, String key, String body) throws Exception {
        var request = post("/api/cabins/{cabinId}/bookings", cabinId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return mockMvc.perform(request);
    }

    // --- Happy path ---

    @Test
    void booksACabinAndReturnsItsPrice() throws Exception {
        book(2, "key-00000001", BODY)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/bookings/3")))
                .andExpect(header().doesNotExist("Idempotent-Replayed"))
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.cabinId").value(2))
                .andExpect(jsonPath("$.price.currency").value("GHS"))
                .andExpect(jsonPath("$.price.nights.length()").value(3))
                .andExpect(jsonPath("$.price.nights[0].rate").value(900.00))
                .andExpect(jsonPath("$.price.total").value(2700.00));

        // The front desk sees the guest's booking at the Location URI.
        mockMvc.perform(get("/api/bookings/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guestName").value("Ama Mensah"));
    }

    @Test
    void allowsAStayStartingOnAnotherStaysCheckOutDay() throws Exception {
        book(2, "key-00000001", BODY).andExpect(status().isCreated());

        book(2, "key-00000002", body("2027-02-13", "2027-02-15", 3))
                .andExpect(status().isCreated());
    }

    @Test
    void allowsTheDatesOfACancelledBookingToBeBookedAgain() throws Exception {
        book(2, "key-00000001", BODY).andExpect(status().isCreated());
        mockMvc.perform(delete("/api/bookings/3")).andExpect(status().isNoContent());

        book(2, "key-00000002", BODY).andExpect(status().isCreated());
    }

    // --- Retry safety ---

    @Test
    void repeatedRequestReturnsTheSameBookingAndCreatesNoDuplicate() throws Exception {
        book(2, "key-00000001", BODY).andExpect(status().isCreated());

        book(2, "key-00000001", BODY)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/bookings/3")))
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.price.total").value(2700.00));

        // Seed booking 1 plus exactly one new booking.
        mockMvc.perform(get("/api/bookings").param("cabinId", "2"))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void reorderedJsonWithExtraSpacesIsTreatedAsTheSameRequest() throws Exception {
        book(2, "key-00000001", BODY).andExpect(status().isCreated());

        String sameDataDifferentLayout = """
                {"phone":"024 400 0111","guestName":"  Ama Mensah ","guests":3,
                 "checkOut":"2027-02-13","checkIn":"2027-02-10"}
                """;
        book(2, "key-00000001", sameDataDifferentLayout)
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(3));
    }

    @Test
    void keyReusedForADifferentRequestIsRejectedWith422() throws Exception {
        book(2, "key-00000001", BODY).andExpect(status().isCreated());

        book(2, "key-00000001", body("2027-02-10", "2027-02-13", 2))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value(422));

        mockMvc.perform(get("/api/bookings").param("cabinId", "2"))
                .andExpect(jsonPath("$.length()").value(2));
    }

    // --- 409 ---

    @Test
    void overlappingDatesAreRejectedWith409() throws Exception {
        book(2, "key-00000001", BODY).andExpect(status().isCreated());

        book(2, "key-00000002", body("2027-02-12", "2027-02-16", 3))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("2027-02-10 to 2027-02-13")));
    }

    // --- 404 ---

    @Test
    void unknownCabinIsRejectedWith404() throws Exception {
        book(99, "key-00000001", BODY)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Cabin 99 not found"));
    }

    // --- 400 ---

    @Test
    void missingIdempotencyKeyIsRejected() throws Exception {
        book(2, null, BODY)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").value("is required"));
    }

    @Test
    void malformedIdempotencyKeyIsRejected() throws Exception {
        book(2, "short", BODY)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());
    }

    @Test
    void invalidBodyIsRejectedWithFieldDetail() throws Exception {
        book(2, "key-00000001", "{\"guests\":0,\"guestName\":\"\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.checkIn").exists())
                .andExpect(jsonPath("$.fields.checkOut").exists())
                .andExpect(jsonPath("$.fields.guests").exists())
                .andExpect(jsonPath("$.fields.guestName").exists())
                .andExpect(jsonPath("$.fields.phone").exists());
    }

    @Test
    void checkInInThePastIsRejected() throws Exception {
        book(2, "key-00000001", body("2026-12-30", "2027-02-13", 3))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.checkIn").value("must be today or later"));
    }

    @Test
    void checkOutNotAfterCheckInIsRejected() throws Exception {
        book(2, "key-00000001", body("2027-02-10", "2027-02-10", 3))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.checkOut").value("must be after checkIn"));
    }

    @Test
    void moreGuestsThanTheCabinSleepsIsRejected() throws Exception {
        book(1, "key-00000001", BODY)   // cabin 1 sleeps 2, request is for 3
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.guests").exists());
    }

    @Test
    void stayLongerThan90NightsIsRejected() throws Exception {
        book(2, "key-00000001", body("2027-02-10", "2027-05-12", 3))   // 91 nights
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.checkOut").value("must be at most 90 nights after checkIn"));
    }

    @Test
    void overlongGuestNameAndPhoneAreRejected() throws Exception {
        String body = """
                {"checkIn":"2027-02-10","checkOut":"2027-02-13","guests":3,
                 "guestName":"%s","phone":"%s"}
                """.formatted("A".repeat(101), "0".repeat(21));

        book(2, "key-00000001", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.guestName").exists())
                .andExpect(jsonPath("$.fields.phone").exists());
    }

    @Test
    void malformedJsonIsRejected() throws Exception {
        book(2, "key-00000001", "{\"checkIn\":\"not-a-date\"")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
