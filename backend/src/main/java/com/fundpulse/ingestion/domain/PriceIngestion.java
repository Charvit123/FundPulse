package com.fundpulse.ingestion.domain;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.ingestion.api.Trigger;
import com.fundpulse.ingestion.persistence.IngestionRuns;
import com.fundpulse.ingestion.persistence.IngestionRuns.Outcome;
import com.fundpulse.ingestion.persistence.IngestionRuns.Status;
import com.fundpulse.ingestion.source.PriceSession;
import com.fundpulse.ingestion.source.PriceSession.PriceFile;
import com.fundpulse.ingestion.source.PriceSource;
import com.fundpulse.ingestion.source.PriceSourceException;
import com.fundpulse.marketdata.api.MarketDataWriter;
import com.fundpulse.marketdata.api.RejectedPrice;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Fetches new price files from the active provider and stores each one in its own transaction. */
@Service
public class PriceIngestion {

    static final String JOB = "STOCK_PRICES";
    static final Duration LEASE = Duration.ofMinutes(10);

    /** Time after the session for the last delayed files to arrive. */
    private static final Duration CATCH_UP = Duration.ofMinutes(30);

    /** How much a price may be newer than the provider's delay allows, to cover clock differences. */
    private static final Duration CLOCK_TOLERANCE = Duration.ofMinutes(2);

    private static final Logger log = LoggerFactory.getLogger(PriceIngestion.class);

    private final PriceSource source;
    private final DataProviders providers;
    private final TradingCalendar calendar;
    private final MarketDataWriter marketData;
    private final IngestionRuns runs;
    private final TransactionTemplate transaction;
    private final PriceIngestionSettings settings;
    private final Clock clock;

    PriceIngestion(ObjectProvider<PriceSource> source, DataProviders providers, TradingCalendar calendar,
            MarketDataWriter marketData, IngestionRuns runs, TransactionTemplate transaction,
            PriceIngestionSettings settings, Clock clock) {
        this.source = source.getIfAvailable();
        this.providers = providers;
        this.calendar = calendar;
        this.marketData = marketData;
        this.runs = runs;
        this.transaction = transaction;
        this.settings = settings;
        this.clock = clock;
    }

    public Result run() {
        DataProvider provider = providers.activePriceProvider().orElse(null);
        if (provider == null) {
            return Result.NO_PROVIDER;
        }
        Instant now = clock.instant();
        LocalDate tradeDate = MarketTime.dateOf(now.minus(provider.declaredDelay()));
        if (!provider.allows(UsageRight.STORE, MarketTime.dateOf(now))) {
            log.warn("The right to store prices from {} is not confirmed, so nothing was fetched", provider.code());
            return Result.NOT_PERMITTED;
        }
        if (settings.marketHoursOnly() && !isDue(now, tradeDate, provider.declaredDelay())) {
            return Result.MARKET_CLOSED;
        }
        OptionalLong runId = runs.start(JOB, provider.code(), Trigger.SCHEDULE, now, LEASE);
        if (runId.isEmpty()) {
            log.info("Price ingestion is already running");
            return Result.ALREADY_RUNNING;
        }
        Outcome outcome = ingest(runId.getAsLong(), provider, tradeDate, now);
        runs.finish(runId.getAsLong(), outcome, clock.instant());
        log.info("Price ingestion {} finished: {}", runId.getAsLong(), outcome);
        return switch (outcome.status()) {
            case SUCCEEDED -> Result.SUCCEEDED;
            case PARTIAL -> Result.PARTIAL;
            case FAILED -> Result.FAILED;
        };
    }

    private boolean isDue(Instant now, LocalDate tradeDate, Duration delay) {
        TradingSession session = calendar.sessionOn(tradeDate).orElse(null);
        return session != null
                && !now.isBefore(session.opensAt().plus(delay))
                && !now.isAfter(session.endsAt().plus(delay).plus(CATCH_UP));
    }

    private Outcome ingest(long runId, DataProvider provider, LocalDate tradeDate, Instant now) {
        Tally tally = new Tally();
        try (PriceSession session = source.open()) {
            marketData.saveSecurities(provider.code(), session.securities(tradeDate).securities());
            Set<String> stored = runs.storedFiles(provider.code(), tradeDate);
            List<String> files = session.priceFiles(tradeDate, now).stream()
                    .filter(file -> !stored.contains(file))
                    .toList();
            for (String file : files) {
                if (!runs.renew(runId, clock.instant(), LEASE)) {
                    return tally.outcome(Status.FAILED, "Lease lost");
                }
                store(runId, provider, tradeDate, session, file, tally);
            }
            return tally.outcome(tally.failed == 0 ? Status.SUCCEEDED : Status.PARTIAL, tally.lastError);
        } catch (RuntimeException e) {
            log.error("Price ingestion {} failed", runId, e);
            return tally.outcome(Status.FAILED, e.getMessage());
        }
    }

    /** One unusable file does not stop the others. It is not recorded as stored, so the next run tries it again. */
    private void store(
            long runId, DataProvider provider, LocalDate tradeDate, PriceSession session, String file, Tally tally) {
        try {
            PriceFile content = session.read(tradeDate, file);
            Instant receivedAt = clock.instant();
            requireDelay(content, provider, receivedAt);
            List<RejectedPrice> rejected = transaction.execute(status -> {
                List<RejectedPrice> refused = marketData.savePrices(
                        provider.code(), tradeDate, content.prices(), runId, receivedAt);
                runs.recordFile(runId, provider.code(), tradeDate, file, content.sha256(),
                        content.prices().size() - refused.size(), refused.size());
                return refused;
            });
            tally.stored++;
            tally.accepted += content.prices().size() - rejected.size();
            tally.rejected += rejected.size();
            if (!rejected.isEmpty()) {
                log.warn("{} prices rejected in {}. First: {}", rejected.size(), file, rejected.getFirst());
            }
        } catch (PriceSourceException e) {
            tally.failed++;
            tally.lastError = file + ": " + e.getMessage();
            log.warn("Price file {} could not be used: {}", file, e.getMessage());
        }
    }

    /**
     * A delayed feed cannot contain fresher prices. If it seems to, its times mean something other than we
     * assume, and showing them would make old prices look new.
     */
    private static void requireDelay(PriceFile file, DataProvider provider, Instant receivedAt) {
        Instant newestPossible = receivedAt.minus(provider.declaredDelay()).plus(CLOCK_TOLERANCE);
        file.prices().stream()
                .filter(price -> price.sourceTime().isAfter(newestPossible))
                .findFirst()
                .ifPresent(price -> {
                    throw new PriceSourceException("Price time " + price.sourceTime()
                            + " is newer than the provider's delay allows. Check the meaning of its times.");
                });
    }

    public enum Result {
        SUCCEEDED, PARTIAL, FAILED, ALREADY_RUNNING, MARKET_CLOSED, NOT_PERMITTED, NO_PROVIDER
    }

    private static final class Tally {
        private int stored;
        private int failed;
        private int accepted;
        private int rejected;
        private String lastError;

        Outcome outcome(Status status, String message) {
            return new Outcome(status, stored, failed, accepted, rejected, message);
        }
    }
}
