package com.fundpulse.ingestion.api;

import java.util.List;

/** Stores ISINs for the stocks of the active price provider, from a CSV file with the columns symbol, series, isin. */
public interface IsinUpload {

    /**
     * Runs to the end before it returns. Never throws for a problem with the file.
     *
     * @param source the origin of the ISINs, which needs a confirmed right to store
     */
    Run store(String source, byte[] content);

    /**
     * @param runId      null when nothing was started
     * @param accepted   rows that are stored
     * @param withIsin   listed stocks that have an ISIN now
     * @param rejected   how many rows could not be used
     * @param rejections the first 100 of them
     */
    record Run(Result result, Long runId, int accepted, int withIsin, int rejected, List<Rejection> rejections,
               String message) {

        public static Run notStarted(Result result, String message) {
            return new Run(result, null, 0, 0, 0, List.of(), message);
        }
    }

    record Rejection(int line, Reason reason) {
    }

    enum Reason {
        MALFORMED_ROW, INVALID_SYMBOL, INVALID_ISIN,
        /** The same stock with different ISINs, or the same ISIN with different symbols. None is used. */
        CONFLICTING_ROWS
    }

    enum Result {
        SUCCEEDED,
        /** Some rows could not be used. */
        PARTIAL,
        FAILED, ALREADY_RUNNING, NOT_PERMITTED, NO_PROVIDER
    }
}
