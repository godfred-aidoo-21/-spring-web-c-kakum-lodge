package com.kakum.lodge.model;

/** What a successful guest booking request produced, so a retry with the same key can be replayed. */
public record IdempotencyRecord(String key, String fingerprint, Booking booking) {
}
