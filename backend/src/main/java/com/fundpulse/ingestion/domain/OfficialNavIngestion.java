package com.fundpulse.ingestion.domain;

import com.fundpulse.ingestion.api.OfficialNavJob;
import com.fundpulse.ingestion.api.Trigger;
import com.fundpulse.ingestion.persistence.IngestionRuns;
import com.fundpulse.ingestion.persistence.IngestionRuns.Outcome;
import com.fundpulse.ingestion.persistence.IngestionRuns.Status;
import com.fundpulse.ingestion.persistence.RejectedNavs;
import com.fundpulse.ingestion.source.NavSourceException;
import com.fundpulse.ingestion.source.OfficialNavSource;
import com.fundpulse.ingestion.source.OfficialNavSource.NavFile;
import com.fundpulse.officialnav.api.NavBatch;
import com.fundpulse.officialnav.api.OfficialNavWriter;
import com.fundpulse.officialnav.api.RejectedNav;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Fetches the latest official NAVs and stores the file as a whole or not at all. A file that was already stored is
 * processed again, because a scheme that was unknown before may be known now. That adds no duplicates.
 */
@Service
class OfficialNavIngestion implements OfficialNavJob {

    static final String JOB = "OFFICIAL_NAV";
    private static final Duration LEASE = Duration.ofMinutes(15);
    private static final int CHECKSUM_IN_NAME = 12;

    private static final Logger log = LoggerFactory.getLogger(OfficialNavIngestion.class);

    private final OfficialNavSource source;
    private final DataProviders providers;
    private final OfficialNavWriter navs;
    private final IngestionRuns runs;
    private final RejectedNavs rejections;
    private final TransactionTemplate transaction;
    private final OfficialNavIngestionSettings settings;
    private final Clock clock;

    OfficialNavIngestion(ObjectProvider<OfficialNavSource> source, DataProviders providers, OfficialNavWriter navs,
            IngestionRuns runs, RejectedNavs rejections, TransactionTemplate transaction,
            OfficialNavIngestionSettings settings, Clock clock) {
        this.source = source.getIfAvailable();
        this.providers = providers;
        this.navs = navs;
        this.runs = runs;
        this.rejections = rejections;
        this.transaction = transaction;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public Run run(Trigger trigger) {
        DataProvider provider = providers.activeNavProvider().orElse(null);
        if (provider == null) {
            return Run.notStarted(Result.NO_PROVIDER, "No source of official NAVs is configured.");
        }
        Instant now = clock.instant();
        if (!provider.allows(UsageRight.STORE, MarketTime.dateOf(now))) {
            log.warn("The right to store NAVs from {} is not confirmed, so nothing was fetched", provider.code());
            return Run.notStarted(Result.NOT_PERMITTED,
                    "The right to store NAVs from " + provider.code() + " is not confirmed.");
        }
        if (trigger == Trigger.SCHEDULE && runs.pause(JOB).isPresent()) {
            return Run.notStarted(Result.PAUSED, "An operator has paused NAV ingestion.");
        }
        OptionalLong started = runs.start(JOB, provider.code(), trigger, now, LEASE);
        if (started.isEmpty()) {
            log.info("NAV ingestion is already running");
            return Run.notStarted(Result.ALREADY_RUNNING, "NAV ingestion is already running.");
        }
        long runId = started.getAsLong();
        Outcome outcome = ingest(runId, provider);
        runs.finish(runId, outcome, clock.instant());
        log.info("NAV ingestion {} finished: {}", runId, outcome);
        Result result = switch (outcome.status()) {
            case SUCCEEDED -> Result.SUCCEEDED;
            case PARTIAL -> Result.PARTIAL;
            case FAILED -> Result.FAILED;
        };
        return new Run(result, runId, outcome.recordsAccepted(), outcome.recordsRejected(), outcome.message());
    }

    private Outcome ingest(long runId, DataProvider provider) {
        try {
            NavFile file = source.fetchLatest();
            requirePlausibleSize(file, provider);
            Instant receivedAt = clock.instant();
            if (!runs.renew(runId, receivedAt, LEASE)) {
                throw new NavSourceException("The run took too long and lost its lease.");
            }
            return transaction.execute(status -> store(runId, provider, file, receivedAt));
        } catch (NavSourceException e) {
            log.error("NAV ingestion {} failed: {}", runId, e.getMessage(), e);
            return new Outcome(Status.FAILED, 0, 1, 0, 0, e.getMessage());
        } catch (RuntimeException e) {
            log.error("NAV ingestion {} failed", runId, e);
            return new Outcome(Status.FAILED, 0, 1, 0, 0, "Unexpected error. The server log has the details.");
        }
    }

    /** A much shorter file is probably incomplete. The NAVs stored before stay as they are. */
    private void requirePlausibleSize(NavFile file, DataProvider provider) {
        if (file.rows() == 0) {
            throw new NavSourceException("The NAV file has no rows.");
        }
        long before = runs.lastRowCount(JOB, provider.code()).orElse(0);
        if (file.rows() * 100L < before * (100 - settings.maxRowDropPercent())) {
            throw new NavSourceException("The NAV file has " + file.rows() + " rows, but the last one had " + before
                    + ". It is probably incomplete.");
        }
    }

    private Outcome store(long runId, DataProvider provider, NavFile file, Instant receivedAt) {
        OfficialNavWriter.Result saved = navs.save(
                new NavBatch(provider.code(), file.records(), file.publishedAt(), receivedAt, runId));
        List<RejectedNav> rejected = new ArrayList<>(file.malformed());
        rejected.addAll(saved.rejected());
        rejections.record(provider.code(), rejected, runId, receivedAt);
        recordFile(runId, provider.code(), file, receivedAt, saved.accepted(), rejected.size());
        String message = saved.added() + " new, " + saved.corrected() + " corrected, " + saved.unchanged()
                + " unchanged" + summary(rejected);
        return new Outcome(saved.accepted() > 0 ? Status.SUCCEEDED : Status.PARTIAL, 1, 0,
                saved.accepted(), rejected.size(), message);
    }

    /** AMFI changes the file under the same name, so the checksum is part of the recorded name. */
    private void recordFile(
            long runId, String provider, NavFile file, Instant receivedAt, int accepted, int rejected) {
        LocalDate day = MarketTime.dateOf(receivedAt);
        String version = file.name() + "#" + file.sha256().substring(0, CHECKSUM_IN_NAME);
        if (!runs.storedFiles(provider, day).contains(version)) {
            runs.recordFile(runId, provider, day, version, file.sha256(), accepted, rejected);
        }
    }

    private static String summary(List<RejectedNav> rejected) {
        return rejected.isEmpty() ? "" : ". Rejected: " + rejected.stream()
                .collect(Collectors.groupingBy(RejectedNav::reason, Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getValue() + " " + entry.getKey())
                .collect(Collectors.joining(", "));
    }
}
