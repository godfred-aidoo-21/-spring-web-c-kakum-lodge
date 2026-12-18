package com.kakum.lodge.controller;

import com.kakum.lodge.dto.AvailabilityResponse;
import com.kakum.lodge.dto.BookingResult;
import com.kakum.lodge.dto.CabinBookingRequest;
import com.kakum.lodge.dto.CabinBookingResponse;
import com.kakum.lodge.service.CabinBookingService;
import com.kakum.lodge.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/cabins/{cabinId}")
@Tag(name = "Guest booking", description = "Retry-safe, conflict-checked booking for guests")
public class CabinBookingController {

    static final String REPLAYED_HEADER = "Idempotent-Replayed";
    private static final String JSON = "application/json";

    private final CabinBookingService service;

    public CabinBookingController(CabinBookingService service) { this.service = service; }

    @PostMapping("/bookings")
    @Operation(summary = "Book a cabin",
            description = "Sending the same request again with the same Idempotency-Key never creates a second booking: "
                    + "the original booking is returned.")
    @ApiResponse(responseCode = "201", description = "Booking created, or the original booking returned for a repeat of the same request",
            headers = {
                    @Header(name = "Location", description = "URI of the booking", schema = @Schema(type = "string", format = "uri")),
                    @Header(name = REPLAYED_HEADER, description = "\"true\" when this is a replay of an earlier request",
                            schema = @Schema(type = "string", allowableValues = "true"))},
            content = @Content(mediaType = JSON, schema = @Schema(implementation = CabinBookingResponse.class)))
    @ApiResponse(responseCode = "400", description = "Invalid input (e.g. check-in in the past, stay over 90 nights, guestName over 100 or phone over 20 characters, more guests than the cabin sleeps), or Idempotency-Key missing or malformed; fields holds the detail",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Cabin not found",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "409", description = "Cabin already booked for overlapping dates",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "422", description = "Idempotency-Key already used for a different request",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    public ResponseEntity<CabinBookingResponse> book(
            @PathVariable Long cabinId,
            @Parameter(name = CabinBookingService.IDEMPOTENCY_KEY, in = ParameterIn.HEADER, required = true,
                    description = "One unique value per booking attempt (a UUID is recommended); send the same value on every retry. Remembered for 24 hours by default (lodge.idempotency-key-ttl).",
                    schema = @Schema(type = "string", pattern = "^[A-Za-z0-9-]{8,64}$"))
            @RequestHeader(name = CabinBookingService.IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @Valid @RequestBody CabinBookingRequest request) {

        BookingResult result = service.book(cabinId, idempotencyKey, request);

        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/bookings/{id}").buildAndExpand(result.booking().id()).toUri();

        ResponseEntity.BodyBuilder response = ResponseEntity.created(location);
        if (result.replayed()) {
            response.header(REPLAYED_HEADER, "true");
        }
        return response.body(result.booking());
    }

    @GetMapping("/availability")
    @Operation(summary = "Check availability and price",
            description = "Booked date ranges and, when the cabin is free, a price quote. "
                    + "A snapshot, not a reservation: a booking can still return 409.")
    @ApiResponse(responseCode = "200", description = "Availability for the window",
            headers = @Header(name = "Cache-Control", description = "Always no-store", schema = @Schema(type = "string")),
            content = @Content(mediaType = JSON, schema = @Schema(implementation = AvailabilityResponse.class)))
    @ApiResponse(responseCode = "400", description = "from/to missing, badly formatted, in the past, in the wrong order or more than 90 nights apart",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Cabin not found",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    public ResponseEntity<AvailabilityResponse> availability(
            @PathVariable Long cabinId,
            @Parameter(description = "First night, yyyy-MM-dd", example = "2027-02-10")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Check-out day, yyyy-MM-dd", example = "2027-02-13")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(service.availability(cabinId, from, to));
    }
}
