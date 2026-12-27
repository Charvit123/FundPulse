package com.fundpulse.holdings.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** How ingestion stores disclosed portfolios. */
public interface HoldingsWriter {

    /** The one fund house that a provider publishes for, or empty when it has none or covers several. */
    Optional<Source> source(String providerCode);

    /**
     * Makes a provider the source of a fund house's portfolios, unless it has one.
     *
     * @return the source, or empty when the fund house already has another provider
     */
    Optional<Source> connect(String providerCode, long amcId, String fileFormat);

    /**
     * Stores the usable portfolios in one transaction. Storing the same batch again changes nothing. A portfolio that
     * differs from the stored one of the same day becomes a new revision.
     */
    Result save(Batch batch);

    /** @param fileFormat selects the adapter that reads the files */
    record Source(String providerCode, long amcId, String fileFormat) {
    }

    /**
     * @param sourceUrl   where the fund house published the file, or null
     * @param publishedOn when it did, or null when unknown
     */
    record Batch(Source source, long fileId, String sourceUrl, LocalDate publishedOn, Instant receivedAt,
            long ingestionRunId, List<PortfolioRecord> portfolios) {
    }

    record Result(List<Stored> stored, List<DisclosureIssue> issues) {
    }

    record Stored(String sheet, String scheme, LocalDate asOf, int holdings, Change change) {
    }

    enum Change {
        ADDED, REVISED, UNCHANGED
    }
}
