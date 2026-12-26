package com.fundpulse.ingestion.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Data that was received but could not be used, for operators. */
public interface RejectedData {

    /** Newest first. */
    Page list(Kind kind, int page, int size);

    enum Kind {
        STOCK_PRICES, OFFICIAL_NAV, PORTFOLIO_DISCLOSURE
    }

    record Page(List<Entry> entries, long total) {
    }

    /**
     * @param key         the stock, scheme code, or place in the file
     * @param reason      code
     * @param effect      code of what was left out, only for portfolios
     * @param sourceText  the original row, or null
     * @param dataDate    only for stock prices
     * @param firstSeenAt the same problem is one entry, however often it comes back
     * @param runId       the latest run that met the problem
     * @param fileId      only for portfolios, like the file name
     */
    record Entry(String provider, String key, String reason, String effect, String sourceText, LocalDate dataDate,
            Instant firstSeenAt, Instant lastSeenAt, long runId, Long fileId, String fileName) {
    }
}
