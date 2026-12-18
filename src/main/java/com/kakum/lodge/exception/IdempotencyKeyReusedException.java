package com.kakum.lodge.exception;

/** An Idempotency-Key was sent again with a different request. */
public class IdempotencyKeyReusedException extends RuntimeException {
    public IdempotencyKeyReusedException(String message) { super(message); }
}
