package com.fundpulse.ingestion.api;

import com.fundpulse.marketdata.api.PriceMonitor;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** What an operator needs to see and switch for stock prices. */
public interface StockPriceControl {

    Health health();

    /** Empty when the schedule is active. */
    Optional<Pause> currentPause();

    /** Runs of the price, end-of-day and ISIN jobs, newest first. */
    RunList runs(int page, int size);

    /** Stops scheduled price fetching until {@link #resume}. A run in progress still ends. */
    void pause(String reason);

    void resume();

    /**
     * @param problems           what needs attention. Empty when everything is in order
     * @param provider           null when prices are switched off, like prices
     * @param rightsEndOn        null when open-ended
     * @param pause              null when the schedule is active
     * @param holidaysKnownUntil the last day for which the trading calendar is complete
     */
    record Health(List<Problem> problems, String provider, LocalDate rightsEndOn, Pause pause,
                  PriceMonitor.Snapshot prices, JobState priceJob, JobState dailyPriceJob,
                  LocalDate holidaysKnownUntil) {
    }

    enum Problem {
        NO_PROVIDER, STORE_RIGHT_NOT_CONFIRMED, DISPLAY_RIGHT_NOT_CONFIRMED,
        /** Within 30 days. */
        RIGHTS_END_SOON,
        PAUSED, REPEATED_FAILURES, PRICES_STALE, NO_PRICES,
        /** The trading day before today has no end-of-day prices. */
        DAILY_PRICES_MISSING,
        STOCKS_WITHOUT_ISIN,
        /** The holidays of the time from 45 days ahead are not known. */
        HOLIDAYS_MISSING
    }

    record Pause(String reason, Instant since) {
    }

    /**
     * @param failuresInARow failed runs since the last one that worked
     * @param nextAttemptAt  when the schedule tries again after repeated failures, or null when it does not wait
     */
    record JobState(Instant lastStartedAt, Instant lastSuccessAt, int failuresInARow, Instant nextAttemptAt) {
    }

    record RunList(List<RunEntry> runs, long total) {
    }

    /** @param status RUNNING, SUCCEEDED, PARTIAL or FAILED */
    record RunEntry(long id, String job, String provider, String startedBy, String status, Instant startedAt,
                    Instant finishedAt, int filesStored, int filesFailed, int accepted, int rejected,
                    String message) {
    }
}
