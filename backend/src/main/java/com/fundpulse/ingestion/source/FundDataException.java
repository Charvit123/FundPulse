package com.fundpulse.ingestion.source;

/** A source of fund data could not be reached or sent something unusable. Messages must not contain secrets. */
public class FundDataException extends RuntimeException {

    private final boolean endsRun;

    /** @param endsRun whether every further request would fail too, for example because the daily limit is reached */
    public FundDataException(String message, boolean endsRun, Throwable cause) {
        super(message, cause);
        this.endsRun = endsRun;
    }

    public boolean endsRun() {
        return endsRun;
    }
}
