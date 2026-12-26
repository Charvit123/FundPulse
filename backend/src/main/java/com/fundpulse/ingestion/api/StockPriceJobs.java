package com.fundpulse.ingestion.api;

import java.time.LocalDate;

/**
 * Lets an operator fetch stock prices now. These runs ignore market hours, a pause and the wait after failures. They
 * never ignore missing rights. Each runs to the end before it returns, and never throws for a problem with the source.
 */
public interface StockPriceJobs {

    /** @param tradeDate a past trading day whose price files were missed, or null for today */
    Run fetchPrices(LocalDate tradeDate);

    /**
     * Reads end-of-day prices again for every trading day in the range, also those that are already stored. Without a
     * range, only the latest trading days that are not stored yet.
     */
    Run fetchDailyPrices(LocalDate from, LocalDate to);

    /**
     * @param runId   null when nothing was started
     * @param files   files that were stored
     * @param message what happened, for operators
     */
    record Run(Result result, Long runId, int files, int accepted, int rejected, String message) {

        public static Run notStarted(Result result, String message) {
            return new Run(result, null, 0, 0, 0, message);
        }
    }

    enum Result {
        SUCCEEDED,
        /** Some files could not be used or were missing. */
        PARTIAL,
        FAILED, ALREADY_RUNNING, MARKET_CLOSED, PAUSED,
        /** The last runs failed, so the schedule waits before it tries again. */
        WAITING_AFTER_FAILURES,
        NOT_PERMITTED, NO_PROVIDER
    }
}
