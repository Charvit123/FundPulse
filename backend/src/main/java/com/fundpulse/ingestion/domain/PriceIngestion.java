package com.fundpulse.ingestion.domain;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.ingestion.api.StockPriceJobs.Result;
import com.fundpulse.ingestion.api.StockPriceJobs.Run;
import com.fundpulse.ingestion.api.Trigger;
import com.fundpulse.ingestion.domain.PriceJobRunner.Progress;
import com.fundpulse.ingestion.persistence.IngestionRuns;
import com.fundpulse.ingestion.persistence.RejectedPrices;
import com.fundpulse.ingestion.source.PriceConnectionException;
import com.fundpulse.ingestion.source.PriceSession;
import com.fundpulse.ingestion.source.PriceSession.PriceFile;
import com.fundpulse.ingestion.source.PriceSourceException;
import com.fundpulse.marketdata.api.MarketDataWriter;
import com.fundpulse.marketdata.api.RejectedPrice;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Fetches new price files of a day from the active provider and stores each one in its own transaction. */
@Service
public class PriceIngestion {

    static final String JOB = "STOCK_PRICES";

    /** Time after the session for the last delayed files to arrive. */
    private static final Duration CATCH_UP = Duration.ofMinutes(30);

    /** How much a price may be newer than the provider's delay allows, to cover clock differences. */
    private static final Duration CLOCK_TOLERANCE = Duration.ofMinutes(2);

    private final PriceJobRunner runner;
    private final TradingCalendar calendar;
    private final MarketDataWriter marketData;
    private final IngestionRuns runs;
    private final RejectedPrices rejections;
    private final TransactionTemplate transaction;
    private final PriceIngestionSettings settings;
    private final Clock clock;

    PriceIngestion(PriceJobRunner runner, TradingCalendar calendar, MarketDataWriter marketData, IngestionRuns runs,
            RejectedPrices rejections, TransactionTemplate transaction, PriceIngestionSettings settings, Clock clock) {
        this.runner = runner;
        this.calendar = calendar;
        this.marketData = marketData;
        this.runs = runs;
        this.rejections = rejections;
        this.transaction = transaction;
        this.settings = settings;
        this.clock = clock;
    }

    /** The scheduled run. */
    public Result run() {
        return run(Trigger.SCHEDULE, null).result();
    }

    /** @param day an earlier trading day, or null for the current one */
    Run run(Trigger trigger, LocalDate day) {
        return runner.run(JOB, trigger, new PriceJobRunner.Work() {
            @Override
            public boolean isDue(DataProvider provider, Instant now) {
                // Only invented prices also exist outside market hours.
                return provider.synthetic() && !settings.marketHoursOnly() || inMarketHours(now, provider.declaredDelay());
            }

            @Override
            public void fetch(PriceSession session, Progress progress) {
                LocalDate current = MarketTime.dateOf(clock.instant().minus(progress.provider.declaredDelay()));
                fetchFiles(session, progress, day == null ? current : day);
            }
        });
    }

    private boolean inMarketHours(Instant now, Duration delay) {
        TradingSession session = calendar.sessionOn(MarketTime.dateOf(now.minus(delay))).orElse(null);
        return session != null
                && !now.isBefore(session.opensAt().plus(delay))
                && !now.isAfter(session.endsAt().plus(delay).plus(CATCH_UP));
    }

    private void fetchFiles(PriceSession session, Progress progress, LocalDate tradeDate) {
        Set<String> stored = runs.storedFiles(progress.provider.code(), tradeDate);
        List<String> files = session.priceFiles(tradeDate, clock.instant()).stream()
                .filter(file -> !stored.contains(file))
                .toList();
        for (String file : files) {
            progress.renewLease();
            store(session, progress, tradeDate, file);
        }
    }

    /** One unusable file does not stop the others. It is not recorded as stored, so the next run tries it again. */
    private void store(PriceSession session, Progress progress, LocalDate tradeDate, String file) {
        DataProvider provider = progress.provider;
        try {
            PriceFile content = session.read(tradeDate, file);
            Instant receivedAt = clock.instant();
            requireDelay(content, provider, receivedAt);
            List<RejectedPrice> rejected = transaction.execute(status -> {
                List<RejectedPrice> refused = marketData.savePrices(
                        provider.code(), tradeDate, content.prices(), progress.runId, receivedAt);
                rejections.record(provider.code(), tradeDate, refused, progress.runId, receivedAt);
                runs.recordFile(progress.runId, provider.code(), tradeDate, file, content.sha256(),
                        content.prices().size() - refused.size(), refused.size());
                return refused;
            });
            progress.stored(file, content.prices().size(), rejected);
        } catch (PriceConnectionException e) {
            throw e;
        } catch (PriceSourceException e) {
            progress.failed(file, e.getMessage());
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
}
