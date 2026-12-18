package com.kakum.lodge.controller;

import com.kakum.lodge.dto.AvailabilityResponse;
import com.kakum.lodge.dto.BookingResult;
import com.kakum.lodge.dto.CabinBookingRequest;
import com.kakum.lodge.dto.CabinBookingResponse;
import com.kakum.lodge.service.CabinBookingService;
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
public class CabinBookingController {

    static final String REPLAYED_HEADER = "Idempotent-Replayed";

    private final CabinBookingService service;

    public CabinBookingController(CabinBookingService service) { this.service = service; }

    @PostMapping("/bookings")
    public ResponseEntity<CabinBookingResponse> book(
            @PathVariable Long cabinId,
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
    public ResponseEntity<AvailabilityResponse> availability(
            @PathVariable Long cabinId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(service.availability(cabinId, from, to));
    }
}
