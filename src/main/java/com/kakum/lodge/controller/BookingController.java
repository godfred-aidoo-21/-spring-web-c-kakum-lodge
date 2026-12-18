package com.kakum.lodge.controller;

import com.kakum.lodge.dto.BookingRequest;
import com.kakum.lodge.dto.BookingResponse;
import com.kakum.lodge.service.BookingService;
import com.kakum.lodge.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/bookings")
@Tag(name = "Bookings (front desk)", description = "Used by the front desk. No overlap check or retry protection; guests use Guest booking.")
public class BookingController {

    private static final String JSON = "application/json";

    private final BookingService service;

    public BookingController(BookingService service) { this.service = service; }

    @GetMapping
    @Operation(summary = "List bookings", description = "Optionally only the bookings for one cabin.")
    @ApiResponse(responseCode = "200", description = "Active bookings",
            content = @Content(mediaType = JSON, array = @ArraySchema(schema = @Schema(implementation = BookingResponse.class))))
    public List<BookingResponse> list(@RequestParam(required = false) Long cabinId) {
        return service.list(cabinId);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Fetch one booking")
    @ApiResponse(responseCode = "200", description = "The booking",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = BookingResponse.class)))
    @ApiResponse(responseCode = "404", description = "Booking not found or cancelled",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    public BookingResponse get(@PathVariable Long id) { return service.get(id); }

    @PostMapping
    @Operation(summary = "Make a booking")
    @ApiResponse(responseCode = "201", description = "Booking created",
            headers = @Header(name = "Location", description = "URI of the booking", schema = @Schema(type = "string", format = "uri")),
            content = @Content(mediaType = JSON, schema = @Schema(implementation = BookingResponse.class)))
    @ApiResponse(responseCode = "400", description = "Invalid input, or check-out not after check-in",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Cabin not found",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    public ResponseEntity<BookingResponse> create(@Valid @RequestBody BookingRequest request) {
        BookingResponse created = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Change a booking")
    @ApiResponse(responseCode = "200", description = "Booking updated",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = BookingResponse.class)))
    @ApiResponse(responseCode = "400", description = "Invalid input, or check-out not after check-in",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Booking or cabin not found",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    public BookingResponse update(@PathVariable Long id, @Valid @RequestBody BookingRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Cancel a booking", description = "Removes it from the active bookings; its history is kept.")
    @ApiResponse(responseCode = "204", description = "Booking cancelled")
    @ApiResponse(responseCode = "404", description = "Booking not found",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
