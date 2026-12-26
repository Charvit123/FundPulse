package com.fundpulse.ingestion.api;

import com.fundpulse.holdings.api.DisclosureIssue;
import com.fundpulse.holdings.api.HoldingsWriter.Stored;
import java.time.LocalDate;
import java.util.List;

/** Reads and stores a portfolio file that an operator got from a fund house. */
public interface PortfolioUpload {

    /** Runs to the end before it returns. Never throws for a problem with the file. */
    Run store(Upload upload);

    /**
     * Reads a stored file again, for example after a missing fund was added.
     *
     * @throws com.fundpulse.shared.api.ResourceNotFoundException when there is no such file
     * @throws com.fundpulse.shared.api.InvalidInputException     when portfolios from a later file are in use
     */
    Run readAgain(long fileId);

    /**
     * @param provider    the source of the file, which decides the fund house and the format
     * @param sourceUrl   where the fund house published the file, or null
     * @param publishedOn when it did, or null when unknown
     */
    record Upload(String provider, String fileName, byte[] content, String sourceUrl, LocalDate publishedOn) {
    }

    /**
     * @param runId  null when nothing was started
     * @param issues every problem that was found. They are also kept in the database
     */
    record Run(Result result, Long runId, String message, List<Stored> portfolios, List<DisclosureIssue> issues) {

        public static Run notStarted(Result result, String message) {
            return new Run(result, null, message, List.of(), List.of());
        }
    }

    enum Result {
        SUCCEEDED,
        /** Some portfolios of the file were rejected, or none could be used. */
        PARTIAL,
        FAILED, ALREADY_RUNNING, NOT_PERMITTED,
        /** No fund house is recorded for the provider, or its file format has no adapter. */
        NOT_SUPPORTED
    }
}
