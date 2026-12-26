package com.fundpulse.ingestion.api;

/** Fetches and stores official NAVs. */
public interface OfficialNavJob {

    /** Runs to the end before it returns. Never throws for a problem with the source. */
    Run run(Trigger trigger);

    /**
     * @param runId    null when the job did not start
     * @param accepted NAVs that are stored now, including those that already were
     * @param message  what happened, for operators
     */
    record Run(Result result, Long runId, int accepted, int rejected, String message) {

        public static Run notStarted(Result result, String message) {
            return new Run(result, null, 0, 0, message);
        }
    }

    enum Result {
        SUCCEEDED,
        /** The file was read, but none of its rows could be used. */
        PARTIAL,
        FAILED, ALREADY_RUNNING, PAUSED, NOT_PERMITTED, NO_PROVIDER
    }
}
