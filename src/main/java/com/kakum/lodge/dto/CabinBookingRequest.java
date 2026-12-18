package com.kakum.lodge.dto;

import com.kakum.lodge.validation.MaxStay;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** A guest's booking request. The cabin comes from the URL. */
@MaxStay
public record CabinBookingRequest(
        @NotNull LocalDate checkIn,
        @NotNull LocalDate checkOut,
        @NotNull @Min(1) Integer guests,
        @NotBlank @Size(max = 100) String guestName,
        @NotBlank @Size(max = 20) String phone) {
}
