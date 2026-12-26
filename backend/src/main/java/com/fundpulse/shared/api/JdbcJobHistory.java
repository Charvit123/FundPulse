package com.fundpulse.shared.api;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Reads the runs of a module from its own table. Newer runs must have higher IDs. */
public abstract class JdbcJobHistory implements JobHistory {

    private final JdbcClient jdbc;
    private final Set<String> jobs;
    private final String runs;

    /**
     * @param select gives the columns id, job, provider, started_by, status, started_at, finished_at, accepted,
     *               rejected and message
     */
    protected JdbcJobHistory(JdbcClient jdbc, Set<String> jobs, String select) {
        this.jdbc = jdbc;
        this.jobs = jobs;
        this.runs = " FROM (" + select + ") AS runs WHERE job = ANY (:jobs) ";
    }

    @Override
    public Set<String> jobs() {
        return jobs;
    }

    @Override
    public List<JobRun> latest(Collection<String> jobs, Status status, int limit) {
        return filtered("SELECT *", jobs, status, " ORDER BY id DESC LIMIT :limit")
                .param("limit", limit)
                .query((rs, row) -> new JobRun(rs.getLong("id"), rs.getString("job"), rs.getString("provider"),
                        rs.getString("started_by"), Status.valueOf(rs.getString("status")), instant(rs, "started_at"),
                        instant(rs, "finished_at"), rs.getLong("accepted"), rs.getLong("rejected"),
                        rs.getString("message")))
                .list();
    }

    @Override
    public long count(Collection<String> jobs, Status status) {
        return filtered("SELECT count(*)", jobs, status, "").query(Long.class).single();
    }

    private JdbcClient.StatementSpec filtered(String select, Collection<String> jobs, Status status, String end) {
        return jdbc.sql(select + runs + "AND status = COALESCE(:status::TEXT, status)" + end)
                .param("jobs", jobs.toArray(String[]::new))
                .param("status", status == null ? null : status.name());
    }

    @Override
    public List<Summary> summary(Instant since) {
        return jdbc.sql("""
                        SELECT job, count(*) AS runs, count(*) FILTER (WHERE status = 'PARTIAL') AS partial,
                               count(*) FILTER (WHERE status = 'FAILED') AS failed,
                               round(avg(extract(EPOCH FROM finished_at - started_at)) * 1000)::BIGINT AS millis
                        """ + runs + "AND started_at >= :since GROUP BY job ORDER BY job")
                .param("jobs", jobs.toArray(String[]::new))
                .param("since", Timestamp.from(since))
                .query((rs, row) -> new Summary(rs.getString("job"), rs.getLong("runs"), rs.getLong("partial"),
                        rs.getLong("failed"), rs.getObject("millis", Long.class)))
                .list();
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
