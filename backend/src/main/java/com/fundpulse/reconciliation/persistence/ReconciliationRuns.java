package com.fundpulse.reconciliation.persistence;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.OptionalLong;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** History of the reconciliation job, and the lease that stops overlapping runs. */
@Repository
public class ReconciliationRuns {

    private final JdbcClient jdbc;

    ReconciliationRuns(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Starts a run, or returns empty when another run still holds its lease. */
    @Transactional
    public OptionalLong start(boolean byOperator, LocalDate from, LocalDate to, Instant now, Duration lease) {
        jdbc.sql("""
                        UPDATE reconciliation_run SET status = 'FAILED', finished_at = :now, message = 'Lease expired'
                        WHERE status = 'RUNNING' AND lease_until < :now
                        """)
                .param("now", Timestamp.from(now))
                .update();
        return jdbc.sql("""
                        INSERT INTO reconciliation_run (status, started_by, from_date, to_date, started_at, lease_until)
                        VALUES ('RUNNING', :startedBy, :from, :to, :now, :leaseUntil)
                        ON CONFLICT ((TRUE)) WHERE status = 'RUNNING' DO NOTHING
                        RETURNING id
                        """)
                .param("startedBy", byOperator ? "OPERATOR" : "SCHEDULE")
                .param("from", from)
                .param("to", to)
                .param("now", Timestamp.from(now))
                .param("leaseUntil", Timestamp.from(now.plus(lease)))
                .query(Long.class)
                .optional()
                .map(OptionalLong::of)
                .orElseGet(OptionalLong::empty);
    }

    /** Extends the lease. Returns false when the run has already lost it and must stop. */
    public boolean renew(long runId, Instant now, Duration lease) {
        return jdbc.sql("UPDATE reconciliation_run SET lease_until = :until WHERE id = :id AND status = 'RUNNING'")
                .param("until", Timestamp.from(now.plus(lease)))
                .param("id", runId)
                .update() == 1;
    }

    public void finish(long runId, boolean succeeded, int compared, int excluded, String message, Instant now) {
        jdbc.sql("""
                        UPDATE reconciliation_run
                        SET status = :status, finished_at = :now, compared = :compared, excluded = :excluded,
                            message = :message
                        WHERE id = :id AND status = 'RUNNING'
                        """)
                .param("status", succeeded ? "SUCCEEDED" : "FAILED")
                .param("now", Timestamp.from(now))
                .param("compared", compared)
                .param("excluded", excluded)
                .param("message", message)
                .param("id", runId)
                .update();
    }
}
