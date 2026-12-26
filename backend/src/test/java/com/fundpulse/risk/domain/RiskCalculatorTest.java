package com.fundpulse.risk.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.marketdata.api.ReferenceSeries.RiskFreeRates;
import com.fundpulse.marketdata.api.ReferenceSeries.TotalReturnLevels;
import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.performance.domain.NavPoints;
import com.fundpulse.risk.api.FundRisk.MetricValue;
import com.fundpulse.risk.api.FundRisk.NoMetric;
import com.fundpulse.risk.api.FundRisk.PeriodRisk;
import com.fundpulse.risk.api.RiskMetric;
import com.fundpulse.risk.api.RiskPeriod;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** Worked out by hand. The fund gains 2% in every second week and nothing in the others, the benchmark 1%. */
class RiskCalculatorTest {

    /** A Friday. */
    private static final LocalDate END = LocalDate.of(2026, 12, 18);

    private List<NavPoint> navs = weekly(156, "1.02");
    private boolean hasBenchmark = true;
    private TotalReturnLevels levels = new TotalReturnLevels(byDay(weekly(156, "1.01")), List.of());
    private RiskFreeRates rates = new RiskFreeRates("Test rate",
            new TreeMap<>(Map.of(END.minusWeeks(156), BigDecimal.ZERO)), null);

    @Test
    void calculatesFromWeeklyReturns() {
        // The average is 1% and every week is 1 point away from it: 1% x √(52 / 51) x √52
        expect(calculate(RiskPeriod.ONE_YEAR), RiskMetric.STANDARD_DEVIATION, "7.2815", 52);
        // 1% x √(156 / 155) x √52
        PeriodRisk threeYears = calculate(RiskPeriod.THREE_YEARS);
        expect(threeYears, RiskMetric.STANDARD_DEVIATION, "7.2343", 156);
        assertThat(threeYears.start()).isEqualTo("2023-12-22");
        assertThat(threeYears.end()).isEqualTo(END);
    }

    @Test
    void measuresAgainstTheBenchmarkOnTheSameDays() {
        PeriodRisk risk = calculate(RiskPeriod.ONE_YEAR);
        expect(risk, RiskMetric.BETA, "2.0000", 52);
        // The difference is 1% or 0: 0.5% x √(52 / 51) x √52
        expect(risk, RiskMetric.TRACKING_ERROR, "3.6407", 52);
    }

    @Test
    void usesTheLatestRateThatIsNotTooOld() {
        rates = everyWeek("0.0365");
        // 7 days are 0.07%. ((1 - 0.07) - 2 x (0.5 - 0.07)) x 52 = 0.07 x 52
        expect(calculate(RiskPeriod.THREE_YEARS), RiskMetric.ALPHA, "3.6400", 156);
        // 0.93 x 52 / 7.2343
        expect(calculate(RiskPeriod.THREE_YEARS), RiskMetric.SHARPE_RATIO, "6.6848", 156);
        // Half of the weeks are 0.07 points below: 0.93 x 52 / (0.07 / √2 x √52)
        expect(calculate(RiskPeriod.THREE_YEARS), RiskMetric.SORTINO_RATIO, "135.4882", 156);

        // A rate counts for 10 days, so one at the start covers two weeks only.
        rates = new RiskFreeRates("Test rate", new TreeMap<>(Map.of(END.minusWeeks(156), BigDecimal.ZERO)), null);
        expectNone(calculate(RiskPeriod.THREE_YEARS), RiskMetric.SHARPE_RATIO, NoMetric.TOO_MANY_GAPS);
    }

    @Test
    void neverFillsAWeekWithoutANav() {
        // One missing week removes two returns, and two missing weeks four.
        navs = without(navs, 10, 20);
        MetricValue deviation = calculate(RiskPeriod.ONE_YEAR).metric(RiskMetric.STANDARD_DEVIATION);
        assertThat(deviation.observations()).isEqualTo(48);
        assertThat(deviation.value()).isNotNull();
        // 90% of 52 is 46.8, so 46 returns are too few. The same gaps matter less in three years.
        navs = without(navs, 30);
        PeriodRisk oneYear = calculate(RiskPeriod.ONE_YEAR);
        assertThat(oneYear.metrics()).allMatch(metric -> metric.value() == null);
        expectNone(oneYear, RiskMetric.MAXIMUM_DRAWDOWN, NoMetric.TOO_MANY_GAPS);
        assertThat(oneYear.drawdown()).isNull();
        assertThat(calculator().falls(RiskPeriod.ONE_YEAR, END)).isNull();
        assertThat(calculate(RiskPeriod.THREE_YEARS).metric(RiskMetric.STANDARD_DEVIATION).observations())
                .isEqualTo(150);
    }

    /** Gaps of the benchmark hide only what needs it. */
    @Test
    void doesNotReplaceAMissingBenchmarkLevel() {
        for (int week = 10; week < 40; week += 10) {
            levels.byDay().remove(END.minusWeeks(week));
        }
        PeriodRisk risk = calculate(RiskPeriod.ONE_YEAR);
        expectNone(risk, RiskMetric.BETA, NoMetric.TOO_MANY_GAPS);
        assertThat(risk.metric(RiskMetric.BETA).observations()).isEqualTo(46);
        expect(risk, RiskMetric.STANDARD_DEVIATION, "7.2815", 52);
    }

    /** Liquid funds have a NAV on Sunday. The week ends on Friday, and in a holiday week on the last day before. */
    @Test
    void takesTheLastNavFromMondayToFriday() {
        List<NavPoint> changed = new ArrayList<>(without(navs, 10));
        BigDecimal value = navs.get(navs.size() - 11).value();
        changed.add(nav(END.minusWeeks(10).minusDays(4), value));
        changed.add(nav(END.minusWeeks(5).plusDays(2), new BigDecimal("500")));
        navs = sorted(changed);
        expect(calculate(RiskPeriod.ONE_YEAR), RiskMetric.STANDARD_DEVIATION, "7.2815", 52);

        // On the Sunday before, it belongs to no week.
        changed.removeIf(nav -> nav.date().equals(END.minusWeeks(10).minusDays(4)));
        changed.add(nav(END.minusWeeks(10).minusDays(5), value));
        navs = sorted(changed);
        assertThat(calculate(RiskPeriod.ONE_YEAR).metric(RiskMetric.STANDARD_DEVIATION).observations()).isEqualTo(50);
    }

    /** The weekly NAVs never fall, but one between them does. */
    @Test
    void takesTheMaximumDrawdownFromEveryNav() {
        BigDecimal friday = navs.get(navs.size() - 6).value();
        List<NavPoint> changed = new ArrayList<>(navs);
        changed.add(nav(END.minusWeeks(5).plusDays(3), friday.multiply(new BigDecimal("0.95"))));
        navs = sorted(changed);
        PeriodRisk risk = calculate(RiskPeriod.ONE_YEAR);
        expect(risk, RiskMetric.MAXIMUM_DRAWDOWN, "-5.0000", 54);
        assertThat(risk.drawdown().low()).isEqualTo(END.minusWeeks(5).plusDays(3));
        expect(risk, RiskMetric.STANDARD_DEVIATION, "7.2815", 52);
    }

    @Test
    void saysWhatIsMissing() {
        PeriodRisk oneYear = calculate(RiskPeriod.ONE_YEAR);
        expectNone(oneYear, RiskMetric.SHARPE_RATIO, NoMetric.PERIOD_TOO_SHORT);
        expectNone(oneYear, RiskMetric.ALPHA, NoMetric.PERIOD_TOO_SHORT);
        expectNone(calculate(RiskPeriod.FIVE_YEARS), RiskMetric.STANDARD_DEVIATION, NoMetric.NOT_ENOUGH_HISTORY);

        rates = null;
        expectNone(calculate(RiskPeriod.THREE_YEARS), RiskMetric.SHARPE_RATIO, NoMetric.RISK_FREE_RATE_MISSING);
        expectNone(calculate(RiskPeriod.THREE_YEARS), RiskMetric.ALPHA, NoMetric.RISK_FREE_RATE_MISSING);
        expect(calculate(RiskPeriod.THREE_YEARS), RiskMetric.BETA, "2.0000", 156);
        levels = null;
        expectNone(calculate(RiskPeriod.THREE_YEARS), RiskMetric.BETA, NoMetric.BENCHMARK_DATA_MISSING);
        hasBenchmark = false;
        expectNone(calculate(RiskPeriod.FIVE_YEARS), RiskMetric.TRACKING_ERROR, NoMetric.BENCHMARK_UNKNOWN);
    }

    @Test
    void aNavThatNeverMovesHasNoRatio() {
        navs = weekly(156, "1");
        rates = everyWeek("0");
        PeriodRisk risk = calculate(RiskPeriod.THREE_YEARS);
        expect(risk, RiskMetric.STANDARD_DEVIATION, "0.0000", 156);
        expectNone(risk, RiskMetric.SHARPE_RATIO, NoMetric.NOT_DEFINED);
    }

    @Test
    void endsWithTheLastWholeWeek() {
        assertThat(RiskCalculator.lastFriday(LocalDate.of(2026, 12, 24))).isEqualTo(END);
        assertThat(RiskCalculator.lastFriday(END)).isEqualTo(END);
    }

    private RiskCalculator calculator() {
        return new RiskCalculator(navs, navs.getFirst().date(), List.of(), hasBenchmark, levels, rates);
    }

    private PeriodRisk calculate(RiskPeriod period) {
        return calculator().calculate(period, END);
    }

    private static RiskFreeRates everyWeek(String rate) {
        TreeMap<LocalDate, BigDecimal> byDay = new TreeMap<>();
        for (int week = 0; week <= 157; week++) {
            byDay.put(END.minusWeeks(week).minusDays(2), new BigDecimal(rate));
        }
        return new RiskFreeRates("Test rate", byDay, null);
    }

    /** One NAV each Friday. It is multiplied by the factor in every second week. */
    private static List<NavPoint> weekly(int weeks, String factor) {
        List<NavPoint> navs = new ArrayList<>();
        BigDecimal value = new BigDecimal("100");
        for (int week = weeks; week >= 0; week--) {
            navs.add(nav(END.minusWeeks(week), value));
            if (week % 2 == 0) {
                value = value.multiply(new BigDecimal(factor), MathContext.DECIMAL128);
            }
        }
        return navs;
    }

    private static NavPoint nav(LocalDate day, BigDecimal value) {
        return NavPoints.nav(day.toString(), value.toPlainString());
    }

    private static Map<LocalDate, BigDecimal> byDay(List<NavPoint> navs) {
        Map<LocalDate, BigDecimal> byDay = new HashMap<>();
        navs.forEach(nav -> byDay.put(nav.date(), nav.value()));
        return byDay;
    }

    private static List<NavPoint> without(List<NavPoint> navs, int... weeksBeforeEnd) {
        List<NavPoint> kept = new ArrayList<>(navs);
        for (int week : weeksBeforeEnd) {
            kept.removeIf(nav -> nav.date().equals(END.minusWeeks(week)));
        }
        return kept;
    }

    private static List<NavPoint> sorted(List<NavPoint> navs) {
        return navs.stream().sorted(Comparator.comparing(NavPoint::date)).toList();
    }

    private static void expect(PeriodRisk risk, RiskMetric metric, String value, int observations) {
        assertThat(risk.metric(metric))
                .isEqualTo(new MetricValue(metric, new BigDecimal(value), observations, null));
    }

    private static void expectNone(PeriodRisk risk, RiskMetric metric, NoMetric reason) {
        assertThat(risk.metric(metric).value()).isNull();
        assertThat(risk.metric(metric).unavailable()).isEqualTo(reason);
    }
}
