package com.fundpulse.ingestion.source;

/** The connection to a provider was lost. The rest of the work may succeed over a new one. */
public class PriceConnectionException extends PriceSourceException {

    public PriceConnectionException(String message, Throwable cause) {
        super(message, cause);
    }
}
