package com.kakum.lodge.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** A guest's booking request. The cabin comes from the URL. */
public record CabinBookingRequest(
        @NotNull LocalDate checkIn,
        @NotNull LocalDate checkOut,
        @NotNull @Min(1) Integer guests,
        @NotBlank String guestName,
        @NotBlank String phone) {
}
