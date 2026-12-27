package com.fundpulse.inav.domain;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.fund.api.SchemeProfile;
import com.fundpulse.holdings.api.DisclosedPortfolios;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedHolding;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedPortfolio;
import com.fundpulse.inav.persistence.EstimateRepository;
import com.fundpulse.inav.persistence.FinishedEstimateRepository;
import com.fundpulse.inav.persistence.FinishedEstimateRepository.ClosedDay;
import com.fundpulse.marketdata.api.EstimatePrices;
import com.fundpulse.marketdata.api.EstimatePrices.Snapshot;
import com.fundpulse.shared.api.MarketTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Repeats the estimates of the last finished session with its official closing prices, for accuracy checks. It stops
 * when the next session opens: a later calculation could use a portfolio that nobody had on that day. Two runs at the
 * same time do no harm, because the first estimate of a fund and day stays.
 */
@Service
public class ClosingEstimateJob {

    private static final Logger log = LoggerFactory.getLogger(ClosingEstimateJob.class);

    private final SchemePlans schemes;
    private final DisclosedPortfolios portfolios;
    private final EstimatePrices prices;
    private final TradingCalendar calendar;
    private final EstimateRepository estimates;
    private final EstimateRelease release;
    private final FinishedEstimateRepository finished;
    private final Clock clock;

    ClosingEstimateJob(SchemePlans schemes, DisclosedPortfolios portfolios, EstimatePrices prices,
            TradingCalendar calendar, EstimateRepository estimates, EstimateRelease release, FinishedEstimateRepository finished, Clock clock) {
        this.schemes = schemes;
        this.portfolios = portfolios;
        this.prices = prices;
        this.calendar = calendar;
        this.estimates = estimates;
        this.release = release;
        this.finished = finished;
        this.clock = clock;
    }

    public Result run() {
        Instant now = clock.instant();
        LocalDate today = MarketTime.dateOf(now);
        if (today.isAfter(calendar.holidaysKnownUntil())) {
            return Result.HOLIDAYS_UNKNOWN;
        }
        TradingSession session = calendar.sessionOn(today).orElse(null);
        if (session != null && !now.isBefore(session.opensAt()) && now.isBefore(session.endsAt())) {
            return Result.MARKET_OPEN;
        }
        if (session == null || now.isBefore(session.opensAt())) {
            session = calendar.sessionBefore(today).orElse(null);
        }
        TradingSession before = session == null ? null : calendar.sessionBefore(session.date()).orElse(null);
        if (before == null) {
            return Result.NO_SESSION;
        }

        LocalDate day = session.date();
        Set<Long> done = finished.schemesWithClosing(EquityMethod.VERSION, day);
        List<SchemeProfile> open = schemes.inCategories(release.categories()).stream()
                .filter(scheme -> !done.contains(scheme.id())).toList();
        if (open.isEmpty()) {
            return Result.UP_TO_DATE;
        }
        Map<Long, DisclosedPortfolio> disclosed =
                portfolios.latestBefore(open.stream().map(SchemeProfile::id).toList(), day);
        Snapshot closes = prices.readCloses(day,
                disclosed.values().stream().flatMap(portfolio -> portfolio.holdings().stream())
                        .map(DisclosedHolding::isin).filter(Objects::nonNull).collect(Collectors.toSet()),
                disclosed.values().stream().map(DisclosedPortfolio::asOf).collect(Collectors.toSet())).orElse(null);
        if (closes == null) {
            return Result.NO_CLOSES;
        }
        ClosedDay closed = new ClosedDay(EquityMethod.VERSION, day, session.endsAt(), now, before.date(),
                closes.reach().provider().code());
        int failed = 0;
        for (SchemeProfile scheme : open) {
            try {
                finished.saveClosing(scheme.id(), closed,
                        EquityMethod.calculate(scheme, disclosed.get(scheme.id()), closes, session));
            } catch (RuntimeException e) {
                log.error("Scheme {} could not be estimated from the closes of {}", scheme.id(), day, e);
                failed++;
            }
        }
        log.info("Estimates from the closes of {}: {} funds, {} failed", day, open.size() - failed, failed);
        return failed == 0 ? Result.SUCCEEDED : Result.PARTIAL;
    }

    public enum Result {
        SUCCEEDED,
        /** Some funds failed. The next run tries them again. */
        PARTIAL,
        MARKET_OPEN,
        /** The calendar does not know the session, or the one before it. */
        NO_SESSION,
        HOLIDAYS_UNKNOWN,
        /** The official closes have not arrived, or may not be used. */
        NO_CLOSES,
        UP_TO_DATE
    }
}
