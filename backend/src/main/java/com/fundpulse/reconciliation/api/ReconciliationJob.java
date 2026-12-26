package com.fundpulse.reconciliation.api;

import java.time.LocalDate;

/** Compares stored estimates with official NAVs. */
public interface ReconciliationJob {

    /**
     * For an operator. Runs to the end before it returns. Repeating it without new data changes nothing.
     *
     * @param from first day, at most 366 days ago, or null for the days that the schedule covers
     */
    Run run(LocalDate from);

    /**
     * @param runId    null when the job did not start
     * @param compared new or changed results with an error figure
     * @param excluded new or changed results without one
     * @param message  what happened, for operators
     */
    record Run(Result result, Long runId, LocalDate from, LocalDate to, int compared, int excluded, String message) {
    }

    enum Result {
        SUCCEEDED, FAILED, ALREADY_RUNNING,
        /** No trading day has ended yet, or its holidays are not known. */
        NOTHING_TO_DO
    }
}
