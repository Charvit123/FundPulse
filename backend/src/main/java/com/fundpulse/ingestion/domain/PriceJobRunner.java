package com.fundpulse.ingestion.domain;

import com.fundpulse.ingestion.api.StockPriceControl.JobState;
import com.fundpulse.ingestion.api.StockPriceJobs.Result;
import com.fundpulse.ingestion.api.StockPriceJobs.Run;
import com.fundpulse.ingestion.api.Trigger;
import com.fundpulse.ingestion.persistence.IngestionRuns;
import com.fundpulse.ingestion.persistence.IngestionRuns.History;
import com.fundpulse.ingestion.persistence.IngestionRuns.Outcome;
import com.fundpulse.ingestion.persistence.IngestionRuns.Status;
import com.fundpulse.ingestion.source.PriceConnectionException;
import com.fundpulse.ingestion.source.PriceSession;
import com.fundpulse.ingestion.source.PriceSource;
import com.fundpulse.ingestion.source.PriceSourceException;
import com.fundpulse.marketdata.api.MarketDataWriter;
import com.fundpulse.marketdata.api.MarketDataWriter.SymbolChange;
import com.fundpulse.marketdata.api.RejectedPrice;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** What both stock price jobs share: rights, pause, waiting after failures, lease, connection and job history. */
@Component
class PriceJobRunner {

    /** One pause covers both jobs. */
    static final String PAUSE = "STOCK_PRICES";

    private static final Duration LEASE = Duration.ofMinutes(10);
    /** Connections in one run. The source itself also tries several times to open each one. */
    private static final int MAX_CONNECTIONS = 3;

    private static final Logger log = LoggerFactory.getLogger(PriceJobRunner.class);

    private final PriceSource source;
    private final DataProviders providers;
    private final MarketDataWriter marketData;
    private final IngestionRuns runs;
    private final PriceIngestionSettings settings;
    private final Clock clock;

    PriceJobRunner(ObjectProvider<PriceSource> source, DataProviders providers, MarketDataWriter marketData,
            IngestionRuns runs, PriceIngestionSettings settings, Clock clock) {
        this.source = source.getIfAvailable();
        this.providers = providers;
        this.marketData = marketData;
        this.runs = runs;
        this.settings = settings;
        this.clock = clock;
    }

    Run run(String job, Trigger trigger, Work work) {
        DataProvider provider = providers.activePriceProvider().orElse(null);
        if (provider == null) {
            return Run.notStarted(Result.NO_PROVIDER, "No source of stock prices is configured.");
        }
        Instant now = clock.instant();
        if (!provider.allows(UsageRight.STORE, MarketTime.dateOf(now))) {
            log.warn("The right to store prices from {} is not confirmed, so nothing was fetched", provider.code());
            return Run.notStarted(Result.NOT_PERMITTED,
                    "The right to store prices from " + provider.code() + " is not confirmed.");
        }
        if (trigger == Trigger.SCHEDULE) {
            if (!work.isDue(provider, now)) {
                return Run.notStarted(Result.MARKET_CLOSED, "Nothing is expected at this time.");
            }
            if (runs.pause(PAUSE).isPresent()) {
                return Run.notStarted(Result.PAUSED, "An operator has paused price fetching.");
            }
            Instant nextAttempt = state(job, provider.code()).nextAttemptAt();
            if (nextAttempt != null && now.isBefore(nextAttempt)) {
                return Run.notStarted(Result.WAITING_AFTER_FAILURES, "Waiting until " + nextAttempt + ".");
            }
        }
        OptionalLong started = runs.start(job, provider.code(), trigger, now, LEASE);
        if (started.isEmpty()) {
            log.info("{} is already running", job);
            return Run.notStarted(Result.ALREADY_RUNNING, "Another run is in progress.");
        }
        long runId = started.getAsLong();
        Outcome outcome = connectAndWork(new Progress(runId, provider), work, job);
        runs.finish(runId, outcome, clock.instant());
        log.info("{} {} finished: {}", job, runId, outcome);
        Result result = switch (outcome.status()) {
            case SUCCEEDED -> Result.SUCCEEDED;
            case PARTIAL -> Result.PARTIAL;
            case FAILED -> Result.FAILED;
        };
        return new Run(result, runId, outcome.filesStored(), outcome.recordsAccepted(), outcome.recordsRejected(),
                outcome.message());
    }

    /** The job's history, and until when its schedule waits after repeated failures. */
    JobState state(String job, String provider) {
        History history = runs.history(job, provider);
        Instant next = history.failuresInARow() >= settings.failuresBeforeWait()
                ? history.lastFailureAt().plus(settings.waitAfterFailures()) : null;
        return new JobState(history.lastStartedAt(), history.lastSuccessAt(), history.failuresInARow(), next);
    }

    /** What was stored before a connection was lost stays, and the work goes on with the rest. */
    private Outcome connectAndWork(Progress progress, Work work, String job) {
        for (int connection = 1; ; connection++) {
            try (PriceSession session = source.open()) {
                saveSecurities(session, progress);
                work.fetch(session, progress);
                return progress.outcome(progress.failed.isEmpty() ? Status.SUCCEEDED : Status.PARTIAL, null);
            } catch (PriceConnectionException e) {
                log.warn("{} {} lost connection {}: {}", job, progress.runId, connection, e.getMessage());
                if (connection == MAX_CONNECTIONS) {
                    return progress.outcome(Status.FAILED, e.getMessage());
                }
            } catch (PriceSourceException e) {
                log.error("{} {} failed: {}", job, progress.runId, e.getMessage(), e);
                return progress.outcome(Status.FAILED, e.getMessage());
            } catch (RuntimeException e) {
                log.error("{} {} failed", job, progress.runId, e);
                return progress.outcome(Status.FAILED, "Unexpected error. The server log has the details.");
            }
        }
    }

    /** Always today's list, also when prices of an earlier day are fetched, so that no old symbol comes back. */
    private void saveSecurities(PriceSession session, Progress progress) {
        PriceSession.SecurityList list = session.securities(MarketTime.dateOf(clock.instant()));
        if (list.securities().isEmpty()) {
            throw new PriceSourceException("The list of securities is empty.");
        }
        List<SymbolChange> changes =
                marketData.saveSecurities(progress.provider.code(), list.publishedOn(), list.securities());
        if (!changes.isEmpty()) {
            log.warn("Symbols changed: {}", changes);
            progress.notes.add("Symbols changed: " + changes.stream().limit(10)
                    .map(change -> change.from() + " to " + change.to()).collect(Collectors.joining(", ")));
        }
    }

    interface Work {

        /** Whether the schedule should run now. */
        boolean isDue(DataProvider provider, Instant now);

        void fetch(PriceSession session, Progress progress);
    }

    /** What one run has done so far, over all its connections. */
    final class Progress {

        final long runId;
        final DataProvider provider;
        final List<String> notes = new ArrayList<>();
        /** File and problem. A file that works in a later attempt is taken out. */
        private final Map<String, String> failed = new LinkedHashMap<>();
        private int stored;
        private int accepted;
        private int rejected;

        private Progress(long runId, DataProvider provider) {
            this.runId = runId;
            this.provider = provider;
        }

        /** Must be called before each file, so that a long run keeps its lease. */
        void renewLease() {
            if (!runs.renew(runId, clock.instant(), LEASE)) {
                throw new PriceSourceException("The run took too long and lost its lease.");
            }
        }

        void stored(String file, int prices, List<RejectedPrice> refused) {
            failed.remove(file);
            stored++;
            accepted += prices - refused.size();
            rejected += refused.size();
        }

        void failed(String file, String problem) {
            log.warn("Price file {} could not be used: {}", file, problem);
            failed.put(file, problem);
        }

        private Outcome outcome(Status status, String problem) {
            List<String> parts = new ArrayList<>();
            if (problem != null) {
                parts.add(problem);
            }
            failed.entrySet().stream().limit(3).forEach(file -> parts.add(file.getKey() + ": " + file.getValue()));
            if (failed.size() > 3) {
                parts.add((failed.size() - 3) + " more files have problems.");
            }
            parts.addAll(notes);
            return new Outcome(status, stored, failed.size(), accepted, rejected,
                    parts.isEmpty() ? null : String.join(" ", parts));
        }
    }
}
