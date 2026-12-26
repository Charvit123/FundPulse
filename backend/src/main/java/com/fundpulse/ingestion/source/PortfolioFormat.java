package com.fundpulse.ingestion.source;

import com.fundpulse.holdings.api.DisclosureIssue;
import com.fundpulse.holdings.api.PortfolioRecord;
import java.util.List;

/** Reads one kind of portfolio file. Implementations only parse. They never touch the database. */
public interface PortfolioFormat {

    /** Matches disclosure_source.file_format. */
    String code();

    /** Every sheet ends either in the portfolios or in the issues. Throws when the file cannot be opened at all. */
    PortfolioFile read(byte[] content);

    record PortfolioFile(List<PortfolioRecord> portfolios, List<DisclosureIssue> issues) {
    }

    /** The file is not of this kind, or is damaged. */
    class UnreadableFileException extends RuntimeException {

        public UnreadableFileException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
