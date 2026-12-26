package com.fundpulse.shared.api;

/** An input that is well formed but does not fit another one. The message follows the field name in a 400 response. */
public class InvalidInputException extends RuntimeException {

    private final String field;

    public InvalidInputException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
