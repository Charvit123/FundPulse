package com.fundpulse.ingestion.source;

/** A source could not be reached or sent an unusable file. Messages must not contain secrets. */
public class NavSourceException extends RuntimeException {

    public NavSourceException(String message) {
        super(message);
    }

    public NavSourceException(String message, Throwable cause) {
        super(message, cause);
    }
}
