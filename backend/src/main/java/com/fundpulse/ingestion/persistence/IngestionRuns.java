package com.fundpulse.ingestion.persistence;

import com.fundpulse.ingestion.api.StockPriceControl.Pause;
import com.fundpulse.ingestion.api.StockPriceControl.RunEntry;
import com.fundpulse.ingestion.api.StockPriceControl.RunList;
import com.fundpulse.ingestion.api.Trigger;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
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
    public OptionalLong start(String job, String provider, Trigger trigger, Instant now, Duration lease) {
        jdbc.sql("""
                        UPDATE ingestion_run SET status = 'FAILED', finished_at = :now, message = 'Lease expired'
                        WHERE job = :job AND status = 'RUNNING' AND lease_until < :now
                        """)
                .param("job", job)
                .param("now", Timestamp.from(now))
                .update();
        return jdbc.sql("""
                        INSERT INTO ingestion_run (job, provider_code, started_by, status, started_at, lease_until)
                        VALUES (:job, :provider, :trigger, 'RUNNING', :now, :leaseUntil)
                        ON CONFLICT (job) WHERE status = 'RUNNING' DO NOTHING
                        RETURNING id
                        """)
                .param("job", job)
                .param("provider", provider)
                .param("trigger", trigger.name())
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
                            records_accepted = :accepted, records_rejected = :rejected, message = :message
                        WHERE id = :id AND status = 'RUNNING'
                        """)
                .param("status", outcome.status().name())
                .param("now", Timestamp.from(now))
                .param("stored", outcome.filesStored())
                .param("failed", outcome.filesFailed())
                .param("accepted", outcome.recordsAccepted())
                .param("rejected", outcome.recordsRejected())
                .param("message", outcome.message())
                .param("id", runId)
                .update();
    }

    /** Rows read by the job's latest usable run, or empty when there was none. */
    public OptionalLong lastRowCount(String job, String provider) {
        return jdbc.sql("""
                        SELECT records_accepted + records_rejected FROM ingestion_run
                        WHERE job = :job AND provider_code = :provider AND status IN ('SUCCEEDED', 'PARTIAL')
                        ORDER BY id DESC LIMIT 1
                        """)
                .param("job", job)
                .param("provider", provider)
                .query(Long.class)
                .optional()
                .map(OptionalLong::of)
                .orElseGet(OptionalLong::empty);
    }

    public Set<String> storedFiles(String provider, LocalDate tradeDate) {
        return jdbc.sql("SELECT file_name FROM ingested_file WHERE provider_code = :provider AND trade_date = :date")
                .param("provider", provider)
                .param("date", tradeDate)
                .query(String.class)
                .set();
    }

    /** A file that is read again replaces its earlier record. */
    public void recordFile(long runId, String provider, LocalDate tradeDate, String fileName, String sha256,
            int accepted, int rejected) {
        jdbc.sql("""
                        INSERT INTO ingested_file (provider_code, trade_date, file_name, sha256, records_accepted,
                                                   records_rejected, ingestion_run_id)
                        VALUES (:provider, :date, :file, :sha256, :accepted, :rejected, :run)
                        ON CONFLICT (provider_code, trade_date, file_name) DO UPDATE
                        SET sha256 = excluded.sha256, records_accepted = excluded.records_accepted,
                            records_rejected = excluded.records_rejected, ingestion_run_id = excluded.ingestion_run_id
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

    /** The latest runs of a job for one provider. A run in progress does not count as a failure. */
    public History history(String job, String provider) {
        return jdbc.sql("""
                        WITH runs AS (SELECT * FROM ingestion_run WHERE job = :job AND provider_code = :provider)
                        SELECT max(started_at) AS last_started,
                               max(finished_at) FILTER (WHERE status IN ('SUCCEEDED', 'PARTIAL')) AS last_success,
                               max(finished_at) FILTER (WHERE status = 'FAILED') AS last_failure,
                               count(*) FILTER (WHERE status = 'FAILED' AND id > COALESCE(
                                   (SELECT max(id) FROM runs WHERE status IN ('SUCCEEDED', 'PARTIAL')), 0)) AS failures
                        FROM runs
                        """)
                .param("job", job)
                .param("provider", provider)
                .query((rs, row) -> new History(instant(rs, "last_started"), instant(rs, "last_success"),
                        instant(rs, "last_failure"), rs.getInt("failures")))
                .single();
    }

    public RunList list(List<String> jobs, int size, long offset) {
        List<RunEntry> runs = jdbc.sql("""
                        SELECT * FROM ingestion_run WHERE job = ANY (:jobs) ORDER BY id DESC LIMIT :size OFFSET :offset
                        """)
                .param("jobs", jobs.toArray(String[]::new))
                .param("size", size)
                .param("offset", offset)
                .query((rs, row) -> new RunEntry(rs.getLong("id"), rs.getString("job"), rs.getString("provider_code"),
                        rs.getString("started_by"), rs.getString("status"), instant(rs, "started_at"),
                        instant(rs, "finished_at"), rs.getInt("files_stored"), rs.getInt("files_failed"),
                        rs.getInt("records_accepted"), rs.getInt("records_rejected"), rs.getString("message")))
                .list();
        long total = jdbc.sql("SELECT count(*) FROM ingestion_run WHERE job = ANY (:jobs)")
                .param("jobs", jobs.toArray(String[]::new))
                .query(Long.class)
                .single();
        return new RunList(runs, total);
    }

    public Optional<Pause> pause(String job) {
        return jdbc.sql("SELECT reason, paused_at FROM ingestion_pause WHERE job = :job")
                .param("job", job)
                .query((rs, row) -> new Pause(rs.getString("reason"), instant(rs, "paused_at")))
                .optional();
    }

    public void setPause(String job, String reason, Instant now) {
        jdbc.sql("""
                        INSERT INTO ingestion_pause (job, reason, paused_at) VALUES (:job, :reason, :now)
                        ON CONFLICT (job) DO UPDATE SET reason = excluded.reason
                        """)
                .param("job", job)
                .param("reason", reason)
                .param("now", Timestamp.from(now))
                .update();
    }

    public void clearPause(String job) {
        jdbc.sql("DELETE FROM ingestion_pause WHERE job = :job").param("job", job).update();
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    /** @param failuresInARow failed runs since the last one that worked */
    public record History(Instant lastStartedAt, Instant lastSuccessAt, Instant lastFailureAt, int failuresInARow) {
    }

    public enum Status {
        SUCCEEDED, PARTIAL, FAILED
    }

    public record Outcome(
            Status status, int filesStored, int filesFailed, int recordsAccepted, int recordsRejected, String message) {
    }
}
