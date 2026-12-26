package com.fundpulse.marketoverview.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.fund.api.FundCatalog.Category;
import com.fundpulse.fund.api.FundCatalog.PlanDescription;
import com.fundpulse.fund.api.OptionType;
import com.fundpulse.fund.api.PlanProfile;
import com.fundpulse.fund.api.PlanType;
import com.fundpulse.inav.api.MarketEstimates.FundMovement;
import com.fundpulse.marketdata.api.ReferenceSeries.TotalReturnLevels;
import com.fundpulse.marketoverview.domain.Breadth.Direction;
import com.fundpulse.marketoverview.domain.CategoryReturns.PeriodMedian;
import com.fundpulse.performance.api.FundReturns.PlanReturns;
import com.fundpulse.performance.api.FundReturns.Result;
import com.fundpulse.performance.api.Unavailable;
import com.fundpulse.shared.api.Median;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Hand-checked examples from docs/FINANCIAL_CALCULATIONS.md. */
class OverviewFiguresTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 24);
    private static final Category LARGE = new Category("large-cap", "Equity Scheme", "Large Cap Fund");
    private static final Category LIQUID = new Category("liquid", "Debt Scheme", "Liquid Fund");

    @Test
    void takesTheMiddleValueOrTheMeanOfTheTwoMiddleOnes() {
        assertThat(Median.of(numbers("3", "-1", "2"))).isEqualByComparingTo("2");
        assertThat(Median.of(numbers("0.0003", "0.0001", "0.0002", "0.0010"))).isEqualByComparingTo("0.00025");
        assertThat(Median.of(List.of())).isNull();
    }

    /** 0.004% is shown as 0.00%, so it is neither up nor down. 0.006% is shown as 0.01%. */
    @ParameterizedTest(name = "{0}: {1} up, {2} down, {3} unchanged, {4}")
    @CsvSource({
            "'0.01 0.02 0.03 -0.01 -0.02', 3, 2, 0, MOSTLY_UP",
            "'0.01 0.02 -0.03 -0.01', 2, 2, 0, MIXED",
            "'0.00006 -0.01 -0.02', 1, 2, 0, MOSTLY_DOWN",
            "'0.00004 -0.00004 0', 0, 0, 3, MOSTLY_UNCHANGED"})
    void countsFundsByTheirShownMovement(String movements, int up, int down, int unchanged, Direction direction) {
        List<FundMovement> funds = Arrays.stream(movements.split(" ")).map(movement -> new FundMovement(1,
                new BigDecimal(movement), BigDecimal.ONE, true, DAY)).toList();
        assertThat(Breadth.of(funds)).isEqualTo(new Breadth(up, down, unchanged, direction));
    }

    @Test
    void hasNoDirectionWithoutFunds() {
        assertThat(Breadth.of(List.of())).isEqualTo(new Breadth(0, 0, 0, null));
    }

    /** The middle of 10, 12 and 20 is 12. The fund without a return is counted, but is not a zero. */
    @Test
    void takesTheMedianReturnOfEachCategory() {
        List<CategoryReturns> result = CategoryReturns.of(
                List.of(plan("A", LARGE), plan("B", LARGE), plan("C", LARGE), plan("D", LARGE), plan("E", LIQUID),
                        plan("F", null)),
                Map.of("A", returns("A", "10", "40", "11.8689"), "B", returns("B", "20", "50", "14.4714"),
                        "C", returns("C", "12", null, null), "D", returns("D", null, null, null),
                        "E", returns("E", "7", null, null), "F", returns("F", "99", null, null)));

        assertThat(result).extracting(CategoryReturns::category).containsExactly(LIQUID, LARGE);
        assertThat(result.getLast().funds()).isEqualTo(4);
        // (11.8689 + 14.4714) / 2 = 13.17015, and the last 5 is rounded to the even digit before it.
        assertThat(result.getLast().periods()).containsExactly(
                new PeriodMedian("1Y", false, new BigDecimal("12.0000"), 3, 0),
                new PeriodMedian("3Y", true, new BigDecimal("13.1702"), 2, 2));
        assertThat(result.getFirst().periods().getLast())
                .isEqualTo(new PeriodMedian("3Y", false, null, 0, 0));
    }

    @Test
    void comparesAnIndexWithItsLastLevelBefore() {
        assertThat(index(Map.of(DAY, "22220", DAY.minusDays(3), "22000", DAY.minusDays(4), "1")))
                .isEqualTo(new IndexLevel("Demo TRI", DAY, new BigDecimal("22220"), DAY.minusDays(3),
                        new BigDecimal("1.0000")));
        assertThat(index(Map.of(DAY, "22220", DAY.minusDays(8), "22000")).change()).isNull();
        assertThat(index(Map.of(DAY, "22220")).previousDay()).isNull();
    }

    /** The session is from 09:15 to 15:30 IST, and the closing auction ends at 15:40. */
    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource({"03:44:59, BEFORE_OPEN", "03:45:00, OPEN", "09:59:59, OPEN", "10:00:00, CLOSING_AUCTION",
            "10:10:00, CLOSED"})
    void knowsWhereTheMarketIsInItsDay(String time, MarketSession.State expected) {
        TradingSession session = new TradingSession(DAY, Instant.parse("2026-12-24T03:45:00Z"),
                Instant.parse("2026-12-24T10:00:00Z"), Instant.parse("2026-12-24T10:10:00Z"));
        assertThat(MarketSession.stateAt(Instant.parse("2026-12-24T" + time + "Z"), DAY, session, null))
                .isEqualTo(expected);
    }

    @Test
    void knowsWhyTheMarketDoesNotOpen() {
        assertThat(MarketSession.stateAt(Instant.EPOCH, DAY.plusDays(1), null, "Christmas"))
                .isEqualTo(MarketSession.State.HOLIDAY);
        assertThat(MarketSession.stateAt(Instant.EPOCH, DAY.plusDays(2), null, null))
                .isEqualTo(MarketSession.State.WEEKEND);
        assertThat(MarketSession.stateAt(Instant.EPOCH, DAY, null, null)).isEqualTo(MarketSession.State.UNKNOWN);
    }

    private static List<BigDecimal> numbers(String... values) {
        return Arrays.stream(values).map(BigDecimal::new).toList();
    }

    private static IndexLevel index(Map<LocalDate, String> levels) {
        return IndexLevel.of("Demo TRI", new TotalReturnLevels(levels.entrySet().stream().collect(
                java.util.stream.Collectors.toMap(Map.Entry::getKey, entry -> new BigDecimal(entry.getValue()))),
                List.of()));
    }

    private static PlanDescription plan(String code, Category category) {
        return new PlanDescription(new PlanProfile(1, 1, 1, code, PlanType.DIRECT, OptionType.GROWTH,
                category == null ? null : category.code()), code, "amc", "AMC", category, null, null, null, null, false,
                List.of());
    }

    private static PlanReturns returns(String code, String oneYear, String threeYears, String perYear) {
        return new PlanReturns(code, DAY, null, List.of(result("1Y", oneYear, null, false),
                result("3Y", threeYears, perYear, true)));
    }

    private static Result result(String period, String percent, String annualised, boolean largeChange) {
        return percent == null
                ? new Result(period, null, null, null, null, false, Unavailable.NOT_ENOUGH_HISTORY)
                : new Result(period, DAY.minusYears(1), DAY, new BigDecimal(percent),
                        annualised == null ? null : new BigDecimal(annualised), largeChange, null);
    }
}
