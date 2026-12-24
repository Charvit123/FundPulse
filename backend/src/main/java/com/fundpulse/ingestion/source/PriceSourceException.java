package com.fundpulse.ingestion.source;

/** A provider could not be reached or sent something unusable. Messages must not contain secrets. */
public class PriceSourceException extends RuntimeException {

    public PriceSourceException(String message) {
        super(message);
    }

    public PriceSourceException(String message, Throwable cause) {
        super(message, cause);
    }
}
