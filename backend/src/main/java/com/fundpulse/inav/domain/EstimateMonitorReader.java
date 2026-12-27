package com.fundpulse.inav.domain;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.inav.api.EstimateMonitor;
import com.fundpulse.inav.persistence.EstimateRepository;
import com.fundpulse.inav.persistence.EstimateRepository.Quality;
import com.fundpulse.shared.api.MarketTime;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class EstimateMonitorReader implements EstimateMonitor {

    /** The delay of the price feed, two of its 5-minute intervals, and the 15 minutes that an estimate may be late. */
    private static final Duration LATE_AFTER = Duration.ofMinutes(45);

    private final EstimateRepository estimates;
    private final EstimateRelease release;
    private final TradingCalendar calendar;
    private final Clock clock;

    EstimateMonitorReader(EstimateRepository estimates, EstimateRelease release, TradingCalendar calendar, Clock clock) {
        this.estimates = estimates;
        this.release = release;
        this.calendar = calendar;
        this.clock = clock;
    }

    @Override
    public Snapshot snapshot() {
        Instant now = clock.instant();
        String method = EquityMethod.VERSION;
        int categories = release.categories().size();
        Quality quality = estimates.newestQuality(method);
        List<Problem> problems = new ArrayList<>();
        if (categories > 0 && isLate(now, quality.valuationAt())) {
            problems.add(Problem.ESTIMATES_LATE);
        }
        if (!quality.withheld().isEmpty()) {
            problems.add(Problem.SOME_ESTIMATES_WITHHELD);
        }
        return new Snapshot(problems, method, estimates.isReleased(method, MarketTime.dateOf(now)), categories,
                quality.valuationAt(), quality.calculatedAt(), quality.shown(), quality.withheld(),
                quality.lowestCoverage(), quality.medianCoverage());
    }

    private boolean isLate(Instant now, Instant newest) {
        LocalDate today = MarketTime.dateOf(now);
        TradingSession session = calendar.sessionOn(today).orElse(null);
        Instant oldestAllowed = now.minus(LATE_AFTER);
        return session != null && now.isBefore(session.endsAt()) && oldestAllowed.isAfter(session.opensAt())
                && (newest == null || newest.isBefore(oldestAllowed));
    }
}
