package com.fundpulse.risk.domain;

import com.fundpulse.marketdata.api.ReferenceSeries.RiskFreeRates;
import com.fundpulse.marketdata.api.ReferenceSeries.TotalReturnLevels;
import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.risk.api.FundRisk.Drawdown;
import com.fundpulse.risk.api.FundRisk.MetricValue;
import com.fundpulse.risk.api.FundRisk.NoMetric;
import com.fundpulse.risk.api.FundRisk.PeriodRisk;
import com.fundpulse.risk.api.RiskMetric;
import com.fundpulse.risk.api.RiskMetric.Unit;
import com.fundpulse.risk.api.RiskPeriod;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Method RISK-1, as docs/FINANCIAL_CALCULATIONS.md defines it. It uses no clock and no database, so the same input always
 * gives the same result.
 *
 * @param navs         oldest first
 * @param firstNavDate of the plan, which can be before the first of the NAVs here
 * @param largeChanges days whose NAV was marked as a large change
 * @param hasBenchmark whether the fund's benchmark is known
 * @param levels       of the benchmark, or null when none may be used
 * @param rates        null when none may be used
 */
record RiskCalculator(List<NavPoint> navs, LocalDate firstNavDate, List<LocalDate> largeChanges, boolean hasBenchmark,
        TotalReturnLevels levels, RiskFreeRates rates) {

    /** How far before the end date NAVs are needed, for the longest period. */
    static final int DAYS_NEEDED = (RiskPeriod.FIVE_YEARS.weeks() + 2) * 7;
    /** A treasury bill auction is once a week, and a holiday can move it. */
    static final int MAX_RATE_AGE_DAYS = 10;

    private static final BigDecimal MINIMUM_COMPLETE = new BigDecimal("0.90");
    private static final BigDecimal DAYS_IN_YEAR = new BigDecimal(365);
    /** From Friday back to Monday. A NAV of the weekend before belongs to no week. */
    private static final int WEEKDAYS_BEFORE_FRIDAY = 4;

    /** The last week that is over on the end date. */
    static LocalDate lastFriday(LocalDate endDate) {
        return endDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.FRIDAY));
    }

    PeriodRisk calculate(RiskPeriod period, LocalDate end) {
        LocalDate start = end.minusWeeks(period.weeks());
        List<Week> weeks = weeks(period, end);
        NoMetric noHistory = noHistory(period, start, weeks);
        List<NavPoint> navsInPeriod = noHistory == null ? within(start, end) : List.of();
        Drawdown drawdown = noHistory == null ? Falls.of(navsInPeriod).largest() : null;
        List<MetricValue> metrics = Arrays.stream(RiskMetric.values()).map(metric -> {
            NoMetric reason = missingInput(metric, period);
            if (reason != null || noHistory != null) {
                return new MetricValue(metric, null, 0, reason != null ? reason : noHistory);
            }
            return metric == RiskMetric.MAXIMUM_DRAWDOWN
                    ? new MetricValue(metric, drawdown.percent(), navsInPeriod.size(), null)
                    : calculate(metric, period, weeks);
        }).toList();
        return new PeriodRisk(period, start, end,
                largeChanges.stream().anyMatch(day -> !navsInPeriod.isEmpty()
                        && day.isAfter(navsInPeriod.getFirst().date()) && !day.isAfter(end)), metrics, drawdown);
    }

    /** Null when there are too few NAVs for the period. */
    Falls falls(RiskPeriod period, LocalDate end) {
        LocalDate start = end.minusWeeks(period.weeks());
        return noHistory(period, start, weeks(period, end)) == null ? Falls.of(within(start, end)) : null;
    }

    /** What a longer wait or more NAVs would not change comes first. */
    private NoMetric missingInput(RiskMetric metric, RiskPeriod period) {
        if (metric.needsBenchmark() && !hasBenchmark) {
            return NoMetric.BENCHMARK_UNKNOWN;
        }
        if (metric.needsBenchmark() && levels == null) {
            return NoMetric.BENCHMARK_DATA_MISSING;
        }
        if (metric.needsRiskFreeRate() && rates == null) {
            return NoMetric.RISK_FREE_RATE_MISSING;
        }
        return metric.needsThreeYears() && period.weeks() < RiskPeriod.THREE_YEARS.weeks()
                ? NoMetric.PERIOD_TOO_SHORT : null;
    }

    private NoMetric noHistory(RiskPeriod period, LocalDate start, List<Week> weeks) {
        if (firstNavDate == null || firstNavDate.isAfter(start)) {
            return NoMetric.NOT_ENOUGH_HISTORY;
        }
        return isComplete(weeks.size(), period) ? null : NoMetric.TOO_MANY_GAPS;
    }

    private MetricValue calculate(RiskMetric metric, RiskPeriod period, List<Week> weeks) {
        List<Week> usable = weeks.stream()
                .filter(week -> !metric.needsBenchmark() || week.benchmark() != null)
                .filter(week -> !metric.needsRiskFreeRate() || week.riskFree() != null)
                .toList();
        if (!isComplete(usable.size(), period)) {
            return new MetricValue(metric, null, usable.size(), NoMetric.TOO_MANY_GAPS);
        }
        List<BigDecimal> fund = usable.stream().map(Week::fund).toList();
        List<BigDecimal> benchmark = usable.stream().map(Week::benchmark).toList();
        List<BigDecimal> riskFree = usable.stream().map(Week::riskFree).toList();
        Optional<BigDecimal> value = switch (metric) {
            case STANDARD_DEVIATION -> Optional.of(RiskMath.standardDeviation(fund));
            case SHARPE_RATIO -> RiskMath.sharpe(fund, riskFree);
            case SORTINO_RATIO -> RiskMath.sortino(fund, riskFree);
            case ALPHA -> RiskMath.alpha(fund, benchmark, riskFree);
            case BETA -> RiskMath.beta(fund, benchmark);
            case TRACKING_ERROR -> Optional.of(RiskMath.trackingError(fund, benchmark));
            case MAXIMUM_DRAWDOWN -> throw new IllegalArgumentException("Not calculated from weekly returns");
        };
        return new MetricValue(metric, value.map(number -> (metric.unit() == Unit.PERCENT
                        ? number.movePointRight(2) : number).setScale(4, RoundingMode.HALF_EVEN)).orElse(null),
                usable.size(), value.isPresent() ? null : NoMetric.NOT_DEFINED);
    }

    private static boolean isComplete(int returns, RiskPeriod period) {
        return BigDecimal.valueOf(returns)
                .compareTo(BigDecimal.valueOf(period.weeks()).multiply(MINIMUM_COMPLETE)) >= 0;
    }

    /** The returns between consecutive weeks. A week without a NAV has none before and after it. */
    private List<Week> weeks(RiskPeriod period, LocalDate end) {
        List<NavPoint> observations = new ArrayList<>();
        int next = 0;
        for (int back = period.weeks(); back >= 0; back--) {
            LocalDate friday = end.minusWeeks(back);
            NavPoint last = null;
            while (next < navs.size() && !navs.get(next).date().isAfter(friday)) {
                last = navs.get(next++);
            }
            observations.add(last == null || last.date().isBefore(friday.minusDays(WEEKDAYS_BEFORE_FRIDAY))
                    ? null : last);
        }
        List<Week> weeks = new ArrayList<>();
        for (int i = 1; i < observations.size(); i++) {
            if (observations.get(i - 1) != null && observations.get(i) != null) {
                weeks.add(week(observations.get(i - 1), observations.get(i)));
            }
        }
        return weeks;
    }

    private Week week(NavPoint from, NavPoint to) {
        BigDecimal benchmark = null;
        if (levels != null) {
            // Exactly the days of the two NAVs. Another day would compare different movements.
            BigDecimal first = levels.byDay().get(from.date());
            BigDecimal last = levels.byDay().get(to.date());
            benchmark = first == null || last == null ? null : RiskMath.change(first, last);
        }
        Map.Entry<LocalDate, BigDecimal> rate = rates == null ? null : rates.byDay().floorEntry(from.date());
        boolean known = rate != null && !rate.getKey().isBefore(from.date().minusDays(MAX_RATE_AGE_DAYS));
        return new Week(RiskMath.change(from.value(), to.value()), benchmark, !known ? null
                : rate.getValue().multiply(BigDecimal.valueOf(ChronoUnit.DAYS.between(from.date(), to.date())))
                        .divide(DAYS_IN_YEAR, MathContext.DECIMAL64));
    }

    /** From the NAV of the first week, or the one after it when that week has none. */
    private List<NavPoint> within(LocalDate start, LocalDate end) {
        LocalDate from = navs.stream().map(NavPoint::date)
                .filter(day -> !day.isBefore(start.minusDays(WEEKDAYS_BEFORE_FRIDAY)) && !day.isAfter(start))
                .reduce((earlier, later) -> later).orElse(start);
        return navs.stream().filter(nav -> !nav.date().isBefore(from) && !nav.date().isAfter(end))
                .toList();
    }

    /** Returns over one week. Those of the benchmark and the risk-free rate are null when not known. */
    private record Week(BigDecimal fund, BigDecimal benchmark, BigDecimal riskFree) {
    }
}
