package com.kakum.lodge.dto;

/** What the service hands the controller: the booking, and whether it is a replay of an earlier request. */
public record BookingResult(CabinBookingResponse booking, boolean replayed) {
}
