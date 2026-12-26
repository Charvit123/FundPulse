package com.fundpulse.ingestion.persistence;

import com.fundpulse.officialnav.api.RejectedNav;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Rows of NAV files that could not be used, for operators to look into. */
@Repository
public class RejectedNavs {

    private static final int BATCH_SIZE = 500;

    private final JdbcTemplate jdbc;

    RejectedNavs(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void record(String provider, Collection<RejectedNav> rejected, long runId, Instant seenAt) {
        jdbc.batchUpdate("""
                INSERT INTO rejected_nav (provider_code, record_key, reason, source_line, first_seen_at, last_seen_at,
                                          ingestion_run_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (provider_code, record_key, reason) DO UPDATE
                SET source_line = excluded.source_line, last_seen_at = excluded.last_seen_at,
                    ingestion_run_id = excluded.ingestion_run_id
                """, rejected, BATCH_SIZE, (statement, row) -> {
            statement.setString(1, provider);
            statement.setString(2, row.key());
            statement.setString(3, row.reason().name());
            statement.setString(4, row.sourceLine());
            statement.setTimestamp(5, Timestamp.from(seenAt));
            statement.setTimestamp(6, Timestamp.from(seenAt));
            statement.setLong(7, runId);
        });
    }
}
