package com.fundpulse.performance.domain;

import com.fundpulse.fund.api.PlanProfile;
import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.officialnav.api.OfficialNavReader;
import com.fundpulse.performance.api.FundReturns.GrowthPeriod;
import com.fundpulse.performance.api.ReturnHistory.Histories;
import com.fundpulse.performance.api.ReturnHistory.PlanHistory;
import com.fundpulse.performance.api.Unavailable;
import com.fundpulse.performance.domain.RollingReturns.Window;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.shared.api.ResourceNotFoundException;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Calculates returns from official NAVs only, following docs/FINANCIAL_CALCULATIONS.md. */
@Service
@Transactional(readOnly = true)
public class PerformanceService {

    /** Periods that start on the same day for every fund. */
    private static final List<ReturnPeriod> COMPARED = Arrays.stream(ReturnPeriod.values())
            .filter(period -> period != ReturnPeriod.ONE_DAY && period != ReturnPeriod.SINCE_FIRST_NAV)
            .toList();

    private final SchemePlans plans;
    private final OfficialNavReader navs;
    private final Clock clock;

    PerformanceService(SchemePlans plans, OfficialNavReader navs, Clock clock) {
        this.plans = plans;
        this.navs = navs;
        this.clock = clock;
    }

    /** Every period of one plan, up to its latest NAV. */
    public Returns ofPlan(String schemeCode) {
        return returns(List.of(find(schemeCode)), List.of(ReturnPeriod.values()));
    }

    /** The same periods for several plans, up to one common end date. */
    public Returns ofPlans(List<String> schemeCodes) {
        List<String> codes = schemeCodes.stream().distinct().toList();
        Map<String, PlanProfile> found = plans.findVisible(codes);
        return returns(codes.stream().map(code -> known(code, found.get(code))).toList(), COMPARED);
    }

    public Rolling rolling(String schemeCode, Window window) {
        PlanProfile plan = find(schemeCode);
        Unavailable unavailable = unsuitable(plan);
        List<NavPoint> series = unavailable == null ? navs.series(plan.id()) : List.of();
        if (unavailable == null) {
            unavailable = series.isEmpty() ? Unavailable.NO_NAV : permission(series);
        }
        if (unavailable != null) {
            return new Rolling(null, List.of(), unavailable, List.of());
        }
        RollingReturns returns = RollingReturns.calculate(series, window);
        if (returns.points().isEmpty()) {
            unavailable = returns.skipped() > 0 ? Unavailable.NO_NAV_NEAR_START : Unavailable.NOT_ENOUGH_HISTORY;
        }
        LocalDate first = series.getFirst().date();
        List<LocalDate> largeChanges = navs.largeChanges(List.of(plan.id())).getOrDefault(plan.id(), List.of())
                .stream().filter(day -> day.isAfter(first)).toList();
        return new Rolling(returns, largeChanges, unavailable, sources(series.stream()));
    }

    /**
     * Each NAV with its change from the one before it, newest first.
     *
     * @param from first day, or null for no limit
     * @param to   last day, or null for no limit
     */
    public Daily daily(String schemeCode, LocalDate from, LocalDate to, int page, int size) {
        PlanProfile plan = find(schemeCode);
        // One more than the page, because the last NAV is compared with the one before it.
        List<NavPoint> found = navs.newestFirst(plan.id(), to, size + 1, (long) page * size);
        Unavailable unavailable = unsuitable(plan) != null ? unsuitable(plan) : permission(found);
        List<LocalDate> largeChanges = navs.largeChanges(List.of(plan.id())).getOrDefault(plan.id(), List.of());
        List<DailyReturn> days = new ArrayList<>();
        for (int i = 0; i < Math.min(size, found.size()); i++) {
            NavPoint nav = found.get(i);
            if (from != null && nav.date().isBefore(from)) {
                break;
            }
            NavPoint previous = i + 1 < found.size() ? found.get(i + 1) : null;
            days.add(new DailyReturn(nav, unavailable != null
                    ? PeriodReturn.without(ReturnPeriod.ONE_DAY, null, unavailable)
                    : PeriodReturn.calculate(ReturnPeriod.ONE_DAY, nav.date(),
                            previous == null ? nav.date() : previous.date(),
                            day -> day.equals(nav.date()) ? nav : previous, largeChanges)));
        }
        return new Daily(days, navs.count(plan.id(), from, to), sources(days.stream().map(DailyReturn::nav)));
    }

    /** NAVs for figures about returns that other modules calculate. */
    public Histories histories(List<String> schemeCodes, int days) {
        List<String> codes = schemeCodes.stream().distinct().toList();
        Map<String, PlanProfile> found = plans.findVisible(codes);
        List<PlanProfile> profiles = codes.stream().map(code -> known(code, found.get(code))).toList();
        List<Long> ids = profiles.stream().filter(plan -> unsuitable(plan) == null).map(PlanProfile::id).toList();
        Map<Long, NavPoint> latest = latest(ids);
        LocalDate end = commonEnd(latest.values());
        Map<Long, LocalDate> firstDates = navs.firstDates(ids);
        Map<Long, List<LocalDate>> largeChanges = navs.largeChanges(ids);
        Map<Long, List<NavPoint>> series = end == null ? Map.of() : navs.between(ids, end.minusDays(days), end);
        return new Histories(end, profiles.stream().map(plan -> {
            LocalDate first = firstDates.get(plan.id());
            List<NavPoint> own = series.getOrDefault(plan.id(), List.of());
            Unavailable unavailable = Stream.of(unsuitable(plan), first == null ? Unavailable.NO_NAV : null,
                            // The latest NAV is left out when its source does not allow calculations.
                            latest.containsKey(plan.id()) ? null : Unavailable.NOT_PERMITTED, permission(own),
                            latest.containsKey(plan.id()) && PeriodReturn.isTooFar(latest.get(plan.id()), end)
                                    ? Unavailable.NO_NAV_NEAR_END : null)
                    .filter(Objects::nonNull).findFirst().orElse(null);
            return new PlanHistory(plan, first, unavailable, unavailable == null ? own : List.of(),
                    largeChanges.getOrDefault(plan.id(), List.of()));
        }).toList());
    }

    /** What 100 rupees at a common start would have become in each plan, up to one common end date. */
    public Growth growth(List<String> schemeCodes, GrowthPeriod period) {
        List<String> codes = schemeCodes.stream().distinct().toList();
        Map<String, PlanProfile> found = plans.findVisible(codes);
        List<PlanProfile> profiles = codes.stream().map(code -> known(code, found.get(code))).toList();
        List<Long> ids = profiles.stream().filter(plan -> unsuitable(plan) == null).map(PlanProfile::id).toList();
        Map<Long, NavPoint> latest = latest(ids);
        LocalDate end = commonEnd(latest.values());
        LocalDate start = end == null ? null : growthStart(end, period, latest, navs.firstDates(ids));
        Map<Long, List<LocalDate>> largeChanges = navs.largeChanges(ids);

        List<DataProvider> sources = new ArrayList<>();
        List<PlanGrowth> results = profiles.stream().map(plan -> {
            Unavailable unavailable = unsuitable(plan);
            List<NavPoint> series = unavailable == null ? navs.series(plan.id()) : List.of();
            if (unavailable == null) {
                unavailable = series.isEmpty() ? Unavailable.NO_NAV : permission(series);
            }
            GrowthOf100 growth = unavailable != null ? GrowthOf100.without(unavailable)
                    : GrowthOf100.calculate(series, start, end);
            if (growth.unavailable() == null) {
                sources.addAll(sources(series.stream()));
            }
            return new PlanGrowth(plan, growth, growth.unavailable() == null && PeriodReturn.hasLargeChange(
                    largeChanges.getOrDefault(plan.id(), List.of()), growth.points().getFirst().day(),
                    growth.points().getLast().day()));
        }).toList();
        return new Growth(start, end, results, sources.stream().distinct().toList());
    }

    /** For the longest shared period, the first day on which every up-to-date plan had a NAV. */
    private static LocalDate growthStart(LocalDate end, GrowthPeriod period, Map<Long, NavPoint> latest,
            Map<Long, LocalDate> firstDates) {
        if (period.length() != null) {
            return end.minus(period.length());
        }
        return latest.entrySet().stream()
                .filter(plan -> !PeriodReturn.isTooFar(plan.getValue(), end))
                .map(plan -> firstDates.get(plan.getKey()))
                // A plan that has only just started must not reduce everything to one day.
                .filter(first -> first.isBefore(end))
                .max(Comparator.naturalOrder())
                .orElse(end);
    }

    private Returns returns(List<PlanProfile> profiles, List<ReturnPeriod> periods) {
        List<Long> ids = profiles.stream().filter(plan -> unsuitable(plan) == null).map(PlanProfile::id).toList();
        LocalDate today = MarketTime.dateOf(clock.instant());
        LocalDate end = commonEnd(latest(ids).values());
        Map<Long, LocalDate> firstDates = navs.firstDates(ids);
        Map<Long, Map<LocalDate, NavPoint>> found = navs.onOrBefore(ids, days(end == null ? today : end, periods,
                firstDates.values()));
        Map<Long, List<LocalDate>> largeChanges = navs.largeChanges(ids);

        List<PlanReturns> results = profiles.stream().map(plan -> {
            LocalDate first = firstDates.get(plan.id());
            Map<LocalDate, NavPoint> byDay = found.getOrDefault(plan.id(), Map.of());
            Unavailable unavailable = Stream.of(unsuitable(plan), first == null ? Unavailable.NO_NAV : null,
                    permission(byDay.values())).filter(Objects::nonNull).findFirst().orElse(null);
            return new PlanReturns(plan, first, unavailable, unavailable != null ? List.of() : periods.stream()
                    .map(period -> PeriodReturn.calculate(period, end, first, byDay::get,
                            largeChanges.getOrDefault(plan.id(), List.of())))
                    .toList());
        }).toList();
        return new Returns(end, results, Warning.of(results), sources(results.stream()
                .flatMap(result -> result.periods().stream())
                .flatMap(period -> Stream.of(period.start(), period.end()))
                .filter(Objects::nonNull)));
    }

    /** The latest NAV of each plan that has one and allows calculations. */
    private Map<Long, NavPoint> latest(List<Long> ids) {
        LocalDate today = MarketTime.dateOf(clock.instant());
        Map<Long, NavPoint> latest = new HashMap<>();
        navs.onOrBefore(ids, List.of(today)).forEach((id, byDay) -> {
            NavPoint nav = byDay.get(today);
            if (permission(List.of(nav)) == null) {
                latest.put(id, nav);
            }
        });
        return latest;
    }

    /**
     * The latest day that every up-to-date plan has reached. A plan that is further behind than a NAV may be used for
     * does not count, so that a closed fund does not move the others into the past.
     */
    static LocalDate commonEnd(Collection<NavPoint> latest) {
        LocalDate newest = latest.stream().map(NavPoint::date).max(Comparator.naturalOrder()).orElse(null);
        return latest.stream()
                .filter(nav -> !PeriodReturn.isTooFar(nav, newest))
                .map(NavPoint::date)
                .min(Comparator.naturalOrder())
                .orElse(null);
    }

    private static Set<LocalDate> days(
            LocalDate end, List<ReturnPeriod> periods, Collection<LocalDate> firstDates) {
        Set<LocalDate> days = new HashSet<>(Set.of(end));
        for (ReturnPeriod period : periods) {
            if (period == ReturnPeriod.SINCE_FIRST_NAV) {
                days.addAll(firstDates);
            } else {
                days.add(period.startFor(end, null));
            }
        }
        return days;
    }

    /** Only growth options keep everything in the NAV. An unknown option is never assumed to be one. */
    private static Unavailable unsuitable(PlanProfile plan) {
        return switch (plan.option()) {
            case GROWTH -> null;
            case IDCW -> Unavailable.PAYOUT_DATA_MISSING;
            case BONUS -> Unavailable.OPTION_NOT_SUPPORTED;
            case null -> Unavailable.OPTION_NOT_SUPPORTED;
        };
    }

    private Unavailable permission(Collection<NavPoint> navs) {
        LocalDate today = MarketTime.dateOf(clock.instant());
        return navs.stream().allMatch(nav -> nav.source().allows(UsageRight.DERIVE, today))
                ? null : Unavailable.NOT_PERMITTED;
    }

    private static List<DataProvider> sources(Stream<NavPoint> navs) {
        return navs.map(NavPoint::source).distinct().sorted(Comparator.comparing(DataProvider::code)).toList();
    }

    private PlanProfile find(String schemeCode) {
        return known(schemeCode, plans.findVisible(List.of(schemeCode)).get(schemeCode));
    }

    private static PlanProfile known(String schemeCode, PlanProfile plan) {
        if (plan == null) {
            throw new ResourceNotFoundException("No fund with the scheme code " + schemeCode + " is available.");
        }
        return plan;
    }

    /** Why the returns of several plans are not like-for-like. */
    public enum Warning {
        DIFFERENT_CATEGORIES,
        DIFFERENT_PLANS,
        /** For at least one period, the NAVs used are not from the same days. */
        DIFFERENT_DATES;

        static Set<Warning> of(List<PlanReturns> results) {
            List<PlanReturns> shown = results.stream().filter(result -> result.unavailable() == null).toList();
            Set<Warning> warnings = EnumSet.noneOf(Warning.class);
            if (differ(shown, result -> result.plan().categoryCode())) {
                warnings.add(DIFFERENT_CATEGORIES);
            }
            if (differ(shown, result -> result.plan().plan())) {
                warnings.add(DIFFERENT_PLANS);
            }
            for (ReturnPeriod period : ReturnPeriod.values()) {
                List<PeriodReturn> returns = shown.stream().flatMap(result -> result.periods().stream())
                        .filter(result -> result.period() == period && result.unavailable() == null).toList();
                if (differ(returns, result -> result.start().date()) || differ(returns, result -> result.end().date())) {
                    warnings.add(DIFFERENT_DATES);
                }
            }
            return warnings;
        }

        /** An unknown value also differs from a known one. */
        private static <T> boolean differ(List<T> items, Function<T, Object> value) {
            return items.stream().map(value).distinct().limit(2).count() > 1;
        }
    }

    /**
     * @param firstNavDate null when no NAV is available
     * @param unavailable  why the plan has no returns at all, or null
     */
    public record PlanReturns(
            PlanProfile plan, LocalDate firstNavDate, Unavailable unavailable, List<PeriodReturn> periods) {
    }

    /** @param endDate null when no plan has a usable NAV */
    public record Returns(
            LocalDate endDate, List<PlanReturns> plans, Set<Warning> warnings, List<DataProvider> sources) {
    }

    public record PlanGrowth(PlanProfile plan, GrowthOf100 growth, boolean largeChange) {
    }

    /** @param startDate null, like the end date, when no plan has a usable NAV */
    public record Growth(LocalDate startDate, LocalDate endDate, List<PlanGrowth> plans, List<DataProvider> sources) {
    }

    /**
     * @param returns      null when none could be calculated at all
     * @param largeChanges days whose NAV was more than 20% away from the one before it
     */
    public record Rolling(RollingReturns returns, List<LocalDate> largeChanges, Unavailable unavailable,
            List<DataProvider> sources) {
    }

    public record DailyReturn(NavPoint nav, PeriodReturn change) {
    }

    public record Daily(List<DailyReturn> days, long total, List<DataProvider> sources) {
    }
}
