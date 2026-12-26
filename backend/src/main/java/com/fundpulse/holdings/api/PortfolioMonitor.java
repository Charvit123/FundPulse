package com.fundpulse.holdings.api;

import java.time.Instant;
import java.time.LocalDate;

/** The state of the stored portfolios, for operators. It ignores display rights, so it must not be published. */
public interface PortfolioMonitor {

    Snapshot snapshot();

    /**
     * @param sources        fund houses whose files can be read
     * @param latestAsOf     newest day of any portfolio, or null
     * @param lastReceivedAt when a new or changed portfolio was last stored, or null
     * @param schemes        funds that are not known to have ended
     * @param current        those whose newest portfolio is at most {@link DisclosedPortfolios#REPLACED_WITHIN_DAYS}
     *                       days old
     * @param overdue        those whose newest portfolio is older
     * @param withoutAny     those without a portfolio
     */
    record Snapshot(long sources, LocalDate latestAsOf, Instant lastReceivedAt, long schemes, long current,
            long overdue, long withoutAny) {
    }
}
