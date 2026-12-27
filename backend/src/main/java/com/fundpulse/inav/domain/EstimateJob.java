package com.fundpulse.inav.domain;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.fund.api.SchemeProfile;
import com.fundpulse.holdings.api.DisclosedPortfolios;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedHolding;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedPortfolio;
import com.fundpulse.inav.persistence.EstimateRepository;
import com.fundpulse.inav.persistence.EstimateRepository.Moment;
import com.fundpulse.inav.persistence.EstimateRuns;
import com.fundpulse.inav.persistence.EstimateRuns.Counts;
import com.fundpulse.inav.persistence.EstimateRuns.Status;
import com.fundpulse.marketdata.api.EstimatePrices;
import com.fundpulse.marketdata.api.EstimatePrices.Reach;
import com.fundpulse.marketdata.api.EstimatePrices.Snapshot;
import com.fundpulse.marketdata.api.FreshnessCalculator;
import com.fundpulse.marketdata.api.FreshnessStatus;
import com.fundpulse.shared.api.MarketTime;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Estimates every fund of the supported categories once for each new price time. A fund that cannot be estimated gets a
 * record that says why. Repeating a run adds nothing.
 */
@Service
public class EstimateJob {

    private static final Duration LEASE = Duration.ofMinutes(5);
    /** As for the prices themselves. */
    private static final Duration PRICE_TOLERANCE = Duration.ofMinutes(10);

    private static final Logger log = LoggerFactory.getLogger(EstimateJob.class);

    private final SchemePlans schemes;
    private final DisclosedPortfolios portfolios;
    private final EstimatePrices prices;
    private final TradingCalendar calendar;
    private final EstimateRepository estimates;
    private final EstimateRelease release;
    private final EstimateRuns runs;
    private final Clock clock;

    EstimateJob(SchemePlans schemes, DisclosedPortfolios portfolios, EstimatePrices prices, TradingCalendar calendar,
            EstimateRepository estimates, EstimateRelease release, EstimateRuns runs, Clock clock) {
        this.schemes = schemes;
        this.portfolios = portfolios;
        this.prices = prices;
        this.calendar = calendar;
        this.estimates = estimates;
        this.release = release;
        this.runs = runs;
        this.clock = clock;
    }

    public Result run() {
        return run(false);
    }

    Result run(boolean byOperator) {
        Reach reach = prices.reach().orElse(null);
        if (reach == null) {
            return Result.NO_PRICES;
        }
        Instant now = clock.instant();
        LocalDate today = MarketTime.dateOf(now);
        if (today.isAfter(calendar.holidaysKnownUntil())) {
            // The operators' health page warns 45 days before.
            return Result.HOLIDAYS_UNKNOWN;
        }
        // The time of the prices decides, not the time of day. A delayed price that arrives after the opening can be
        // from before it.
        TradingSession session = calendar.sessionOn(today).orElse(null);
        Instant valuation = reach.pricesAsOf();
        if (session == null || !isIn(session, valuation)) {
            return Result.MARKET_CLOSED;
        }
        TradingSession before = calendar.sessionBefore(today).orElse(null);
        if (before == null) {
            return Result.MARKET_CLOSED;
        }
        if (FreshnessCalculator.calculate(now, valuation, reach.provider().declaredDelay(), PRICE_TOLERANCE, session,
                before) == FreshnessStatus.STALE) {
            return Result.PRICES_STALE;
        }
        if (runs.isDone(EquityMethod.VERSION, valuation)) {
            return Result.UP_TO_DATE;
        }
        OptionalLong started =
                runs.start(EquityMethod.VERSION, reach.provider().code(), valuation, byOperator, now, LEASE);
        if (started.isEmpty()) {
            log.info("Estimates are already being calculated");
            return Result.ALREADY_RUNNING;
        }
        return calculate(started.getAsLong(), session, before.date());
    }

    private Result calculate(long runId, TradingSession session, LocalDate baseNavDate) {
        Counts counts = new Counts(0, 0, 0);
        try {
            List<SchemeProfile> supported = schemes.inCategories(release.categories());
            Map<Long, DisclosedPortfolio> disclosed = portfolios.latestBefore(
                    supported.stream().map(SchemeProfile::id).toList(), session.date());
            Snapshot snapshot = prices.read(isins(disclosed), disclosed.values().stream()
                    .map(DisclosedPortfolio::asOf).collect(Collectors.toSet())).orElse(null);
            if (snapshot == null || !isIn(session, snapshot.reach().pricesAsOf())) {
                runs.finish(runId, Status.FAILED, counts, "The prices are no longer available.", clock.instant());
                return Result.FAILED;
            }
            Moment moment = new Moment(EquityMethod.VERSION, session.date(), snapshot.reach().pricesAsOf(),
                    clock.instant(), baseNavDate, snapshot.reach().provider().code(), runId);
            Set<Long> done = estimates.schemesAt(moment.method(), moment.valuationTime());
            for (SchemeProfile scheme : supported) {
                if (done.contains(scheme.id())) {
                    continue;
                }
                if (!runs.renew(runId, clock.instant(), LEASE)) {
                    log.error("Estimate run {} took too long and lost its lease", runId);
                    return Result.FAILED;
                }
                counts = counts.plus(estimate(scheme, disclosed.get(scheme.id()), snapshot, session, moment));
            }
        } catch (RuntimeException e) {
            log.error("Estimate run {} failed", runId, e);
            runs.finish(runId, Status.FAILED, counts, "Unexpected error. The server log has the details.",
                    clock.instant());
            return Result.FAILED;
        }
        Status status = counts.failed() == 0 ? Status.SUCCEEDED : Status.PARTIAL;
        runs.finish(runId, status, counts, null, clock.instant());
        log.info("Estimate run {} finished: {}", runId, counts);
        return status == Status.SUCCEEDED ? Result.SUCCEEDED : Result.PARTIAL;
    }

    /** One fund that fails does not stop the others. It has no estimate for this moment, and the next run tries it. */
    private Counts estimate(SchemeProfile scheme, DisclosedPortfolio portfolio, Snapshot snapshot,
            TradingSession session, Moment moment) {
        try {
            Estimate estimate = EquityMethod.calculate(scheme, portfolio, snapshot, session);
            estimates.save(scheme.id(), moment, estimate);
            return estimate.status() == Estimate.Status.WITHHELD ? new Counts(0, 1, 0) : new Counts(1, 0, 0);
        } catch (RuntimeException e) {
            log.error("Scheme {} could not be estimated", scheme.id(), e);
            return new Counts(0, 0, 1);
        }
    }

    private static boolean isIn(TradingSession session, Instant time) {
        return !time.isBefore(session.opensAt()) && !time.isAfter(session.endsAt());
    }

    private static Set<String> isins(Map<Long, DisclosedPortfolio> portfolios) {
        return portfolios.values().stream().flatMap(portfolio -> portfolio.holdings().stream())
                .map(DisclosedHolding::isin).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    public enum Result {
        SUCCEEDED,
        /** Some funds failed. */
        PARTIAL,
        FAILED,
        /** There are no prices, or they may not be used in calculations. */
        NO_PRICES,
        /** The newest prices are not from a session of today. */
        MARKET_CLOSED,
        HOLIDAYS_UNKNOWN,
        PRICES_STALE,
        /** Everything is calculated for the newest prices. */
        UP_TO_DATE,
        ALREADY_RUNNING
    }
}
