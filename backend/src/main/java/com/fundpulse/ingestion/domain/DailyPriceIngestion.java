package com.fundpulse.ingestion.domain;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.ingestion.api.StockPriceJobs.Run;
import com.fundpulse.ingestion.api.Trigger;
import com.fundpulse.ingestion.domain.PriceJobRunner.Progress;
import com.fundpulse.ingestion.persistence.IngestionRuns;
import com.fundpulse.ingestion.persistence.RejectedPrices;
import com.fundpulse.ingestion.source.PriceConnectionException;
import com.fundpulse.ingestion.source.PriceSession;
import com.fundpulse.ingestion.source.PriceSession.DailyFile;
import com.fundpulse.ingestion.source.PriceSourceException;
import com.fundpulse.marketdata.api.MarketDataWriter;
import com.fundpulse.marketdata.api.RejectedPrice;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Fetches the official end-of-day prices, one file for each trading day. */
@Service
public class DailyPriceIngestion {

    static final String JOB = "DAILY_STOCK_PRICES";

    /** Trading days that the schedule fills in after an outage. An operator can go further back. */
    private static final int CATCH_UP_SESSIONS = 7;

    private final PriceJobRunner runner;
    private final TradingCalendar calendar;
    private final MarketDataWriter marketData;
    private final IngestionRuns runs;
    private final RejectedPrices rejections;
    private final TransactionTemplate transaction;
    private final Clock clock;

    DailyPriceIngestion(PriceJobRunner runner, TradingCalendar calendar, MarketDataWriter marketData,
            IngestionRuns runs, RejectedPrices rejections, TransactionTemplate transaction, Clock clock) {
        this.runner = runner;
        this.calendar = calendar;
        this.marketData = marketData;
        this.runs = runs;
        this.rejections = rejections;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** The scheduled run: the latest trading days that are not stored yet. */
    public Run run() {
        return run(Trigger.SCHEDULE, null, null);
    }

    /** @param from first and {@code to} last day, both read again if they are stored. Null for the days not stored yet */
    Run run(Trigger trigger, LocalDate from, LocalDate to) {
        return runner.run(JOB, trigger, new PriceJobRunner.Work() {
            @Override
            public boolean isDue(DataProvider provider, Instant now) {
                return !missingDays(provider).isEmpty();
            }

            @Override
            public void fetch(PriceSession session, Progress progress) {
                List<LocalDate> days = from == null
                        ? withPortfolioDays(missingDays(progress.provider), progress.provider)
                        : from.datesUntil(to.plusDays(1)).filter(day -> calendar.sessionOn(day).isPresent()).toList();
                for (LocalDate day : days) {
                    progress.renewLease();
                    store(session, progress, day);
                }
            }
        });
    }

    /** Oldest first. A day counts from the end of its session. */
    private List<LocalDate> missingDays(DataProvider provider) {
        Instant now = clock.instant();
        LocalDate tomorrow = MarketTime.dateOf(now).plusDays(1);
        return Stream.iterate(calendar.sessionBefore(tomorrow), Optional::isPresent,
                        session -> calendar.sessionBefore(session.get().date()))
                .map(Optional::get)
                .filter(session -> session.endsAt().isBefore(now))
                .limit(CATCH_UP_SESSIONS)
                .map(TradingSession::date)
                .filter(day -> !runs.storedFiles(provider.code(), day).contains(recordName(day)))
                .sorted()
                .toList();
    }

    /**
     * Adds the days of portfolios whose shares have no price of that day yet, for example of a fund that was added
     * later. Only providers that are asked about single stocks have such gaps in a stored day.
     */
    private List<LocalDate> withPortfolioDays(List<LocalDate> missing, DataProvider provider) {
        Set<LocalDate> days = new TreeSet<>(missing);
        runner.sharesByPortfolioDay().forEach((day, isins) -> calendar.sessionBefore(day.plusDays(1))
                .map(TradingSession::date)
                .filter(session -> runs.storedFiles(provider.code(), session).contains(recordName(session)))
                .filter(session -> !marketData.hasDailyPrices(provider.code(), session, isins))
                .ifPresent(days::add));
        return List.copyOf(days);
    }

    private void store(PriceSession session, Progress progress, LocalDate day) {
        String provider = progress.provider.code();
        String name = recordName(day);
        try {
            DailyFile file = session.dailyPrices(day).orElse(null);
            if (file == null) {
                if (day.equals(MarketTime.dateOf(clock.instant()))) {
                    progress.notes.add("The end-of-day prices of " + day + " are not published yet.");
                } else {
                    progress.failed(name, "The provider has no end-of-day prices for this day.");
                }
                return;
            }
            if (file.prices().isEmpty()) {
                throw new PriceSourceException(file.name() + " has no prices.");
            }
            Instant receivedAt = clock.instant();
            List<RejectedPrice> rejected = transaction.execute(status -> {
                List<RejectedPrice> refused =
                        marketData.saveDailyPrices(provider, day, file.prices(), progress.runId, receivedAt);
                rejections.record(provider, day, refused, progress.runId, receivedAt);
                runs.recordFile(progress.runId, provider, day, name, file.sha256(),
                        file.prices().size() - refused.size(), refused.size());
                return refused;
            });
            progress.stored(name, file.prices().size(), rejected);
        } catch (PriceConnectionException e) {
            throw e;
        } catch (PriceSourceException e) {
            progress.failed(name, e.getMessage());
        }
    }

    /** The same for every provider, so that a stored day can be recognised without a connection. */
    private static String recordName(LocalDate day) {
        return "END_OF_DAY " + day;
    }
}
