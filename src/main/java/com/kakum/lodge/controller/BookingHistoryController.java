package com.kakum.lodge.controller;

import com.kakum.lodge.dto.BookingEventResponse;
import com.kakum.lodge.service.BookingHistoryService;
import com.kakum.lodge.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/bookings/{bookingId}/history")
@Tag(name = "Booking history", description = "Append-only record of every change to a booking")
public class BookingHistoryController {

    private static final String JSON = "application/json";

    private final BookingHistoryService service;

    public BookingHistoryController(BookingHistoryService service) { this.service = service; }

    @GetMapping
    @Operation(summary = "Get a booking's history",
            description = "Every event for the booking, oldest first, each with a snapshot of the booking. "
                    + "Still available after the booking is cancelled.")
    @ApiResponse(responseCode = "200", description = "The booking's events",
            content = @Content(mediaType = JSON, array = @ArraySchema(schema = @Schema(implementation = BookingEventResponse.class))))
    @ApiResponse(responseCode = "404", description = "No booking with this id has ever existed (including a zero or negative id)",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    public List<BookingEventResponse> history(
            @Parameter(description = "Booking id. Ids are positive; a zero or negative id returns 404.", example = "3")
            @PathVariable Long bookingId) {
        return service.historyOf(bookingId);
    }
}
