package com.fundpulse.ingestion.persistence;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.OptionalLong;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Job history, the lease that stops overlapping runs, and the files already stored. */
@Repository
public class IngestionRuns {

    private final JdbcClient jdbc;

    IngestionRuns(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Starts a run, or returns empty when another run of the job still holds its lease. */
    @Transactional
    public OptionalLong start(String job, String provider, Instant now, Duration lease) {
        jdbc.sql("""
                        UPDATE ingestion_run SET status = 'FAILED', finished_at = :now, message = 'Lease expired'
                        WHERE job = :job AND status = 'RUNNING' AND lease_until < :now
                        """)
                .param("job", job)
                .param("now", Timestamp.from(now))
                .update();
        return jdbc.sql("""
                        INSERT INTO ingestion_run (job, provider_code, status, started_at, lease_until)
                        VALUES (:job, :provider, 'RUNNING', :now, :leaseUntil)
                        ON CONFLICT (job) WHERE status = 'RUNNING' DO NOTHING
                        RETURNING id
                        """)
                .param("job", job)
                .param("provider", provider)
                .param("now", Timestamp.from(now))
                .param("leaseUntil", Timestamp.from(now.plus(lease)))
                .query(Long.class)
                .optional()
                .map(OptionalLong::of)
                .orElseGet(OptionalLong::empty);
    }

    /** Extends the lease. Returns false when the run has already lost it and must stop. */
    public boolean renew(long runId, Instant now, Duration lease) {
        return jdbc.sql("UPDATE ingestion_run SET lease_until = :until WHERE id = :id AND status = 'RUNNING'")
                .param("until", Timestamp.from(now.plus(lease)))
                .param("id", runId)
                .update() == 1;
    }

    public void finish(long runId, Outcome outcome, Instant now) {
        jdbc.sql("""
                        UPDATE ingestion_run
                        SET status = :status, finished_at = :now, files_stored = :stored, files_failed = :failed,
                            prices_accepted = :accepted, prices_rejected = :rejected, message = :message
                        WHERE id = :id AND status = 'RUNNING'
                        """)
                .param("status", outcome.status().name())
                .param("now", Timestamp.from(now))
                .param("stored", outcome.filesStored())
                .param("failed", outcome.filesFailed())
                .param("accepted", outcome.pricesAccepted())
                .param("rejected", outcome.pricesRejected())
                .param("message", outcome.message())
                .param("id", runId)
                .update();
    }

    public Set<String> storedFiles(String provider, LocalDate tradeDate) {
        return jdbc.sql("SELECT file_name FROM ingested_file WHERE provider_code = :provider AND trade_date = :date")
                .param("provider", provider)
                .param("date", tradeDate)
                .query(String.class)
                .set();
    }

    public void recordFile(long runId, String provider, LocalDate tradeDate, String fileName, String sha256,
            int accepted, int rejected) {
        jdbc.sql("""
                        INSERT INTO ingested_file (provider_code, trade_date, file_name, sha256, prices_accepted,
                                                   prices_rejected, ingestion_run_id)
                        VALUES (:provider, :date, :file, :sha256, :accepted, :rejected, :run)
                        """)
                .param("provider", provider)
                .param("date", tradeDate)
                .param("file", fileName)
                .param("sha256", sha256)
                .param("accepted", accepted)
                .param("rejected", rejected)
                .param("run", runId)
                .update();
    }

    public enum Status {
        SUCCEEDED, PARTIAL, FAILED
    }

    public record Outcome(
            Status status, int filesStored, int filesFailed, int pricesAccepted, int pricesRejected, String message) {
    }
}
