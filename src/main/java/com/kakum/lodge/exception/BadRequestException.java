package com.kakum.lodge.exception;

import java.util.Map;

public class BadRequestException extends RuntimeException {

    private final Map<String, String> fields;

    public BadRequestException(String message) {
        this(message, Map.of());
    }

    public BadRequestException(String message, Map<String, String> fields) {
        super(message);
        this.fields = Map.copyOf(fields);
    }

    /** A 400 that points at the one field that is wrong. */
    public static BadRequestException forField(String field, String problem) {
        return new BadRequestException("Invalid request", Map.of(field, problem));
    }

    public Map<String, String> getFields() { return fields; }
}
