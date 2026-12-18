package com.kakum.lodge.exception;

/** The cabin is already booked for overlapping dates. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) { super(message); }
}
