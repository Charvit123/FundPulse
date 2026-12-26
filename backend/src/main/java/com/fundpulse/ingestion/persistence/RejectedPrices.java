package com.fundpulse.ingestion.persistence;

import com.fundpulse.marketdata.api.RejectedPrice;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Prices that could not be used, for operators to look into. */
@Repository
public class RejectedPrices {

    private static final int BATCH_SIZE = 500;

    private final JdbcTemplate jdbc;

    RejectedPrices(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void record(
            String provider, LocalDate tradeDate, Collection<RejectedPrice> rejected, long runId, Instant seenAt) {
        // One statement must not touch a row twice.
        Collection<RejectedPrice> distinct = rejected.stream().distinct().toList();
        jdbc.batchUpdate("""
                INSERT INTO rejected_price (provider_code, record_key, reason, trade_date, first_seen_at, last_seen_at,
                                            ingestion_run_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (provider_code, record_key, reason) DO UPDATE
                SET trade_date = excluded.trade_date, last_seen_at = excluded.last_seen_at,
                    ingestion_run_id = excluded.ingestion_run_id
                """, distinct, BATCH_SIZE, (statement, price) -> {
            statement.setString(1, provider);
            statement.setString(2, price.key());
            statement.setString(3, price.reason().name());
            statement.setObject(4, tradeDate);
            statement.setTimestamp(5, Timestamp.from(seenAt));
            statement.setTimestamp(6, Timestamp.from(seenAt));
            statement.setLong(7, runId);
        });
    }
}
