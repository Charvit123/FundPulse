package com.fundpulse.inav.persistence;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.OptionalLong;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** History of the estimate job, and the lease that stops overlapping runs. */
@Repository
public class EstimateRuns {

    private final JdbcClient jdbc;

    EstimateRuns(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Starts a run, or returns empty when another run still holds its lease. */
    @Transactional
    public OptionalLong start(String method, String priceProvider, Instant valuation, boolean byOperator, Instant now,
            Duration lease) {
        jdbc.sql("""
                        UPDATE estimate_run SET status = 'FAILED', finished_at = :now, message = 'Lease expired'
                        WHERE status = 'RUNNING' AND lease_until < :now
                        """)
                .param("now", Timestamp.from(now))
                .update();
        return jdbc.sql("""
                        INSERT INTO estimate_run (method_version, price_provider_code, valuation_time, started_by, status,
                                                  started_at, lease_until)
                        VALUES (:method, :provider, :valuation, :startedBy, 'RUNNING', :now, :leaseUntil)
                        ON CONFLICT ((TRUE)) WHERE status = 'RUNNING' DO NOTHING
                        RETURNING id
                        """)
                .param("method", method)
                .param("provider", priceProvider)
                .param("valuation", Timestamp.from(valuation))
                .param("startedBy", byOperator ? "OPERATOR" : "SCHEDULE")
                .param("now", Timestamp.from(now))
                .param("leaseUntil", Timestamp.from(now.plus(lease)))
                .query(Long.class)
                .optional()
                .map(OptionalLong::of)
                .orElseGet(OptionalLong::empty);
    }

    /** Extends the lease. Returns false when the run has already lost it and must stop. */
    public boolean renew(long runId, Instant now, Duration lease) {
        return jdbc.sql("UPDATE estimate_run SET lease_until = :until WHERE id = :id AND status = 'RUNNING'")
                .param("until", Timestamp.from(now.plus(lease)))
                .param("id", runId)
                .update() == 1;
    }

    public void finish(long runId, Status status, Counts counts, String message, Instant now) {
        jdbc.sql("""
                        UPDATE estimate_run
                        SET status = :status, finished_at = :now, shown = :shown, withheld = :withheld,
                            failed = :failed, message = :message
                        WHERE id = :id AND status = 'RUNNING'
                        """)
                .param("status", status.name())
                .param("now", Timestamp.from(now))
                .param("shown", counts.shown())
                .param("withheld", counts.withheld())
                .param("failed", counts.failed())
                .param("message", message)
                .param("id", runId)
                .update();
    }

    /** Whether every fund was handled for these prices. */
    public boolean isDone(String method, Instant valuation) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM estimate_run
                                       WHERE method_version = :method AND valuation_time = :valuation
                                         AND status = 'SUCCEEDED')
                        """)
                .param("method", method)
                .param("valuation", Timestamp.from(valuation))
                .query(Boolean.class)
                .single();
    }

    /** The price time of the newest run that has ended and stored estimates. */
    public Optional<Instant> latestFinished(String method) {
        return jdbc.sql("""
                        SELECT valuation_time FROM estimate_run
                        WHERE method_version = :method AND status IN ('SUCCEEDED', 'PARTIAL') AND shown + withheld > 0
                        ORDER BY valuation_time DESC LIMIT 1
                        """)
                .param("method", method)
                .query(Timestamp.class)
                .optional()
                .map(Timestamp::toInstant);
    }

    public enum Status {
        SUCCEEDED, PARTIAL, FAILED
    }

    /** @param shown schemes with a movement */
    public record Counts(int shown, int withheld, int failed) {

        public Counts plus(Counts more) {
            return new Counts(shown + more.shown, withheld + more.withheld, failed + more.failed);
        }
    }
}
