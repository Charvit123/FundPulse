package com.fundpulse.admin.domain;

import com.fundpulse.shared.api.JobHistory.Summary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.lang.management.ManagementFactory;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** A few figures of this instance of the application. They start again from zero when it does, except the jobs. */
@Service
public class OperationalMetrics {

    private static final Duration JOB_PERIOD = Duration.ofHours(24);

    private final MeterRegistry meters;
    private final JobOverview jobs;
    private final JdbcClient jdbc;
    private final Clock clock;

    OperationalMetrics(MeterRegistry meters, JobOverview jobs, JdbcClient jdbc, Clock clock) {
        this.meters = meters;
        this.jobs = jobs;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public Metrics read() {
        Runtime runtime = Runtime.getRuntime();
        return new Metrics(Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime()),
                runtime.totalMemory() - runtime.freeMemory(), runtime.maxMemory(),
                gauge("hikaricp.connections.active"), gauge("hikaricp.connections.max"),
                jdbc.sql("SELECT pg_database_size(current_database())").query(Long.class).single(),
                requests(), jobs.summary(clock.instant().minus(JOB_PERIOD)));
    }

    /** Requests to the API, without health checks. */
    private Requests requests() {
        long total = 0;
        long refused = 0;
        long failed = 0;
        double millis = 0;
        double slowest = 0;
        for (Timer timer : meters.find("http.server.requests").timers()) {
            String uri = timer.getId().getTag("uri");
            if (uri != null && uri.startsWith("/actuator")) {
                continue;
            }
            total += timer.count();
            millis += timer.totalTime(TimeUnit.MILLISECONDS);
            slowest = Math.max(slowest, timer.max(TimeUnit.MILLISECONDS));
            String status = timer.getId().getTag("status");
            if (status != null && status.startsWith("4")) {
                refused += timer.count();
            } else if (status != null && status.startsWith("5")) {
                failed += timer.count();
            }
        }
        return new Requests(total, refused, failed, total == 0 ? null : Math.round(millis / total),
                total == 0 ? null : Math.round(slowest));
    }

    private Long gauge(String name) {
        Gauge gauge = meters.find(name).gauge();
        return gauge == null || Double.isNaN(gauge.value()) ? null : Math.round(gauge.value());
    }

    /**
     * @param databaseConnections in use, or null when not known, like the largest number
     * @param jobs                runs of the last 24 hours
     */
    public record Metrics(Instant startedAt, long memoryUsedBytes, long memoryMaxBytes, Long databaseConnections,
            Long databaseConnectionsMax, long databaseBytes, Requests requests, List<Summary> jobs) {
    }

    /**
     * @param clientErrors  answers with a 4xx status
     * @param serverErrors  answers with a 5xx status
     * @param averageMillis null without requests
     * @param slowestMillis of the last few minutes
     */
    public record Requests(long total, long clientErrors, long serverErrors, Long averageMillis,
            Long slowestMillis) {
    }
}
