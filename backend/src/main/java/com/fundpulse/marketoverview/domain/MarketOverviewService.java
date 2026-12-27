package com.fundpulse.marketoverview.domain;

import com.fundpulse.inav.api.MarketEstimates;
import com.fundpulse.inav.api.MarketEstimates.Basis;
import com.fundpulse.inav.api.MarketEstimates.MedianPoint;
import com.fundpulse.marketoverview.domain.MarketOverview.Mover;
import com.fundpulse.shared.api.SharedResult;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Serves the overview to all visitors from one calculation, because it covers every fund. */
@Service
public class MarketOverviewService {

    private static final int LISTED_MOVERS = 10;

    private final SharedResult<Current> current;
    private final MarketEstimates estimates;

    MarketOverviewService(MarketOverviewReader reader, MarketEstimates estimates, MarketOverviewSettings settings,
            Clock clock) {
        this.estimates = estimates;
        this.current = new SharedResult<>(() -> {
            MarketOverview overview = reader.read();
            return new Current(overview, movers(overview, null, LISTED_MOVERS));
        }, settings.keepFor(), clock);
    }

    public Current current() {
        return current.get();
    }

    /**
     * The largest estimated rises and falls. A fund that is shown as 0.00% is in neither list.
     *
     * @param category code of one category, or null for all
     */
    public Movers movers(MarketOverview from, String category, int limit) {
        List<Mover> all = from.estimates().movers().stream()
                .filter(mover -> category == null || mover.plan().category().code().equals(category)).toList();
        List<Mover> rises = all.stream().filter(mover -> Breadth.sign(mover.estimate().movement()) > 0)
                .limit(limit).toList();
        List<Mover> falls = all.reversed().stream().filter(mover -> Breadth.sign(mover.estimate().movement()) < 0)
                .limit(limit).toList();
        return new Movers(all.size(), withCourse(rises, from), withCourse(falls, from));
    }

    private List<MoverCourse> withCourse(List<Mover> movers, MarketOverview from) {
        Basis basis = from.estimates().day().basis();
        if (movers.isEmpty()) {
            return List.of();
        }
        Map<Long, Map<Instant, BigDecimal>> courses = estimates.courses(
                movers.stream().map(mover -> mover.estimate().schemeId()).toList(), basis.tradeDate(),
                basis.valuationAt());
        List<Instant> times = from.estimates().day().medians().stream().map(MedianPoint::valuationAt).toList();
        return movers.stream().map(mover -> {
            Map<Instant, BigDecimal> course = courses.getOrDefault(mover.estimate().schemeId(), Map.of());
            return new MoverCourse(mover, times.stream().map(course::get).toList());
        }).toList();
    }

    /** Whether visitors must be told that the accuracy of the estimates has not been checked. */
    public boolean areEstimatesUnverified() {
        return estimates.areUnverified();
    }

    /** @param movers the largest of all categories */
    public record Current(MarketOverview overview, Movers movers) {
    }

    /**
     * @param funds funds with an estimate that the lists were chosen from
     * @param rises the largest first
     * @param falls the largest first
     */
    public record Movers(int funds, List<MoverCourse> rises, List<MoverCourse> falls) {
    }

    /** @param course movement at each time of the day's medians, with null where the fund had no estimate */
    public record MoverCourse(Mover mover, List<BigDecimal> course) {
    }
}
