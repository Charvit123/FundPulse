package com.fundpulse.ingestion.domain;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.ingestion.api.StockPriceControl;
import com.fundpulse.ingestion.api.StockPriceJobs;
import com.fundpulse.ingestion.api.Trigger;
import com.fundpulse.ingestion.persistence.IngestionRuns;
import com.fundpulse.marketdata.api.FreshnessStatus;
import com.fundpulse.marketdata.api.PriceMonitor;
import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
class StockPriceOperations implements StockPriceJobs, StockPriceControl {

    static final int RIGHTS_WARNING_DAYS = 30;
    private static final int HOLIDAYS_WARNING_DAYS = 45;
    /** Keeps one request to a reasonable length. A longer history takes several. */
    private static final int MAX_DAYS = 366;

    private final PriceIngestion prices;
    private final DailyPriceIngestion dailyPrices;
    private final PriceJobRunner runner;
    private final PriceMonitor monitor;
    private final IngestionRuns runs;
    private final TradingCalendar calendar;
    private final DataProviders providers;
    private final Clock clock;

    StockPriceOperations(PriceIngestion prices, DailyPriceIngestion dailyPrices, PriceJobRunner runner,
            PriceMonitor monitor, IngestionRuns runs, TradingCalendar calendar, DataProviders providers, Clock clock) {
        this.prices = prices;
        this.dailyPrices = dailyPrices;
        this.runner = runner;
        this.monitor = monitor;
        this.runs = runs;
        this.calendar = calendar;
        this.providers = providers;
        this.clock = clock;
    }

    @Override
    public Run fetchPrices(LocalDate tradeDate) {
        if (tradeDate != null) {
            requireNotFuture("tradeDate", tradeDate);
            if (calendar.sessionOn(tradeDate).isEmpty()) {
                throw new InvalidInputException("tradeDate", "must be a trading day that the calendar covers");
            }
        }
        return prices.run(Trigger.OPERATOR, tradeDate);
    }

    @Override
    public Run fetchDailyPrices(LocalDate from, LocalDate to) {
        if (from == null && to == null) {
            return dailyPrices.run(Trigger.OPERATOR, null, null);
        }
        if (from == null || to == null) {
            throw new InvalidInputException(from == null ? "from" : "to", "is needed too");
        }
        requireNotFuture("to", to);
        if (from.isAfter(to)) {
            throw new InvalidInputException("from", "must not be after to");
        }
        if (from.plusDays(MAX_DAYS).isBefore(to)) {
            throw new InvalidInputException("from", "must be at most " + MAX_DAYS + " days before to");
        }
        if (from.datesUntil(to.plusDays(1)).noneMatch(day -> calendar.sessionOn(day).isPresent())) {
            throw new InvalidInputException("from", "and to must include a trading day that the calendar covers");
        }
        return dailyPrices.run(Trigger.OPERATOR, from, to);
    }

    private void requireNotFuture(String field, LocalDate day) {
        if (day.isAfter(today())) {
            throw new InvalidInputException(field, "must not be in the future");
        }
    }

    @Override
    public Health health() {
        LocalDate today = today();
        LocalDate holidaysUntil = calendar.holidaysKnownUntil();
        Pause pause = runs.pause(PriceJobRunner.PAUSE).orElse(null);
        List<Problem> problems = new ArrayList<>();
        addIf(problems, Problem.PAUSED, pause != null);
        addIf(problems, Problem.HOLIDAYS_MISSING, holidaysUntil.isBefore(today.plusDays(HOLIDAYS_WARNING_DAYS)));
        DataProvider provider = providers.activePriceProvider().orElse(null);
        if (provider == null) {
            problems.addFirst(Problem.NO_PROVIDER);
            return new Health(problems, null, null, pause, null, null, null, holidaysUntil);
        }

        PriceMonitor.Snapshot snapshot = monitor.snapshot(provider.code());
        JobState priceJob = runner.state(PriceIngestion.JOB, provider.code());
        JobState dailyJob = runner.state(DailyPriceIngestion.JOB, provider.code());
        LocalDate lastSession = calendar.sessionBefore(today).map(TradingSession::date).orElse(null);
        addIf(problems, Problem.STORE_RIGHT_NOT_CONFIRMED, !provider.allows(UsageRight.STORE, today));
        addIf(problems, Problem.DISPLAY_RIGHT_NOT_CONFIRMED, !provider.allows(UsageRight.DISPLAY, today));
        addIf(problems, Problem.RIGHTS_END_SOON, provider.rightsEndOn() != null
                && provider.rightsEndOn().isBefore(today.plusDays(RIGHTS_WARNING_DAYS)));
        addIf(problems, Problem.REPEATED_FAILURES,
                priceJob.nextAttemptAt() != null || dailyJob.nextAttemptAt() != null);
        addIf(problems, Problem.NO_PRICES, snapshot.status() == FreshnessStatus.UNAVAILABLE);
        addIf(problems, Problem.PRICES_STALE, snapshot.status() == FreshnessStatus.STALE);
        addIf(problems, Problem.DAILY_PRICES_MISSING, lastSession != null
                && (snapshot.latestDailyDate() == null || snapshot.latestDailyDate().isBefore(lastSession)));
        addIf(problems, Problem.STOCKS_WITHOUT_ISIN, snapshot.withoutIsin() > 0);
        return new Health(problems, provider.code(), provider.rightsEndOn(), pause, snapshot, priceJob, dailyJob,
                holidaysUntil);
    }

    private static void addIf(List<Problem> problems, Problem problem, boolean present) {
        if (present) {
            problems.add(problem);
        }
    }

    @Override
    public RunList runs(int page, int size) {
        return runs.list(List.of(PriceIngestion.JOB, DailyPriceIngestion.JOB, IsinIngestion.JOB), size,
                (long) page * size);
    }

    @Override
    public Optional<Pause> currentPause() {
        return runs.pause(PriceJobRunner.PAUSE);
    }

    @Override
    public void pause(String reason) {
        runs.setPause(PriceJobRunner.PAUSE, reason, clock.instant());
    }

    @Override
    public void resume() {
        runs.clearPause(PriceJobRunner.PAUSE);
    }

    private LocalDate today() {
        return MarketTime.dateOf(clock.instant());
    }
}
