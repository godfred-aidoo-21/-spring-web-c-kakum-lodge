package com.kakum.lodge.model;

/** A successful guest booking request, kept so a retry with the same key gets the same booking back. */
public record IdempotencyRecord(String key, String fingerprint, Booking booking) {
}
