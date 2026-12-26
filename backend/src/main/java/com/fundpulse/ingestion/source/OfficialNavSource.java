package com.fundpulse.ingestion.source;

import com.fundpulse.officialnav.api.NavRecord;
import com.fundpulse.officialnav.api.RejectedNav;
import java.time.Instant;
import java.util.List;

/** A source of official NAVs. Implementations only fetch and parse. They never touch the database. */
public interface OfficialNavSource {

    /** Matches data_provider.code. */
    String providerCode();

    /** The latest NAV of every scheme, or a {@link NavSourceException} after the last attempt failed. */
    NavFile fetchLatest();

    /**
     * @param sha256      checksum of the file as received
     * @param publishedAt when the source says it last changed the file, or null
     * @param malformed   rows that could not be read
     */
    record NavFile(
            String name, String sha256, Instant publishedAt, List<NavRecord> records, List<RejectedNav> malformed) {

        public int rows() {
            return records.size() + malformed.size();
        }
    }
}
