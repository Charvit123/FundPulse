package com.fundpulse.ingestion.api;

/** Fetches details, NAVs and portfolios of the configured funds from one source. */
public interface FundDataJob {

    /** Runs to the end before it returns. Never throws for a problem with the source. */
    Run run(Trigger trigger);

    /** @param runId null when nothing was started */
    record Run(Result result, Long runId, String message) {
    }

    enum Result {
        SUCCEEDED,
        /** Something is missing. The message says what, and the next run tries it again. */
        PARTIAL,
        FAILED, ALREADY_RUNNING, NOT_PERMITTED, NO_PROVIDER,
        /** Everything that should be there by now is stored, so no request was made. */
        NOTHING_TO_DO
    }
}
