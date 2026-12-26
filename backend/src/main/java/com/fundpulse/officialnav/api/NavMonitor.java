package com.fundpulse.officialnav.api;

import java.time.Instant;
import java.time.LocalDate;

/** The state of the stored NAVs, for operators. It ignores display rights, so it must not be published. */
public interface NavMonitor {

    Snapshot snapshot();

    /**
     * @param expectedDate   the latest trading day whose NAV should have arrived, or null when the calendar does not
     *                       reach back that far
     * @param latestDate     newest NAV date of any plan, or null
     * @param lastReceivedAt when a new or corrected NAV was last stored, or null
     * @param plans          plans of schemes that are not known to have ended
     * @param upToDate       those with a NAV of the expected date or later
     * @param behind         those whose newest NAV is older
     * @param withoutNav     those without any
     */
    record Snapshot(LocalDate expectedDate, LocalDate latestDate, Instant lastReceivedAt, long plans, long upToDate,
            long behind, long withoutNav) {
    }
}
