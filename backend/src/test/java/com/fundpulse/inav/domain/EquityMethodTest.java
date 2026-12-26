package com.fundpulse.inav.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.fund.api.SchemeProfile;
import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedHolding;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedPortfolio;
import com.fundpulse.inav.domain.Estimate.EstimatedHolding;
import com.fundpulse.inav.domain.Estimate.Status;
import com.fundpulse.inav.domain.Estimate.WeightBasis;
import com.fundpulse.marketdata.api.EstimatePrices.Action;
import com.fundpulse.marketdata.api.EstimatePrices.CorporateActions;
import com.fundpulse.marketdata.api.EstimatePrices.Period;
import com.fundpulse.marketdata.api.EstimatePrices.Quote;
import com.fundpulse.marketdata.api.EstimatePrices.Reach;
import com.fundpulse.marketdata.api.EstimatePrices.Snapshot;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The examples of docs/FINANCIAL_CALCULATIONS.md, worked out by hand. All values are invented. The session is
 * Thursday 24 December 2026, 09:15 to 15:40 IST, and prices reach 11:00 IST.
 */
class EquityMethodTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 24);
    private static final LocalDate DISCLOSED = LocalDate.of(2026, 11, 30);
    private static final Instant PRICE_TIME = Instant.parse("2026-12-24T05:30:00Z");
    private static final TradingSession SESSION = new TradingSession(TODAY, Instant.parse("2026-12-24T03:45:00Z"),
            Instant.parse("2026-12-24T10:00:00Z"), Instant.parse("2026-12-24T10:10:00Z"));
    private static final SchemeProfile FUND = new SchemeProfile(1, true, false);

    private final List<DisclosedHolding> holdings = new ArrayList<>();
    private final Map<String, Quote> quotes = new HashMap<>();
    private final Set<String> ambiguous = new HashSet<>();
    private final Map<String, List<Action>> actions = new HashMap<>();
    private List<Period> known = List.of(new Period(LocalDate.MIN, LocalDate.MAX));
    private Map<LocalDate, Map<String, BigDecimal>> closes = Map.of();
    private LocalDate asOf = DISCLOSED;

    /** 50% up 1%, 40% down 0.5%, 5% without a price, 5% cash. */
    @Test
    void assumesThatUnpricedSharesMoveLikeTheAverageOfThePricedOnes() {
        share("A", "0.50", "100", "101");
        share("B", "0.40", "200", "199");
        unlisted("C", "0.05");
        hold("TREPS", AssetClass.CASH, "0.05");

        Estimate estimate = calculate();

        // Priced: 0.50% - 0.20% = 0.30%. Over 90% priced and applied to 95% equity: 0.30% x 95 / 90 = 0.316667%.
        assertThat(estimate.movement()).isEqualByComparingTo("0.0031666667");
        assertThat(estimate.pricedMovement()).isEqualByComparingTo("0.003");
        // 90 / 95 = 94.736842%, rounded down.
        assertThat(estimate.coverage()).isEqualByComparingTo("0.9473684210");
        assertThat(estimate.status()).isEqualTo(Status.PARTIAL);
        assertThat(estimate.weightBasis()).isEqualTo(WeightBasis.DISCLOSED);
        assertThat(estimate.equityWeight()).isEqualByComparingTo("0.95");
        assertThat(estimate.cashWeight()).isEqualByComparingTo("0.05");
        assertThat(estimate.holdings()).extracting(EstimatedHolding::problem)
                .containsExactly(null, null, HoldingProblem.NOT_LISTED);
        // Not zero: the contribution of the share without a price is not known.
        assertThat(estimate.holdings().get(2).contribution()).isNull();
        assertThat(estimate.holdings().getFirst().contribution()).isEqualByComparingTo("0.005");
        assertThat(estimate.priced()).isEqualTo(2);
        assertThat(estimate.unpriced()).isEqualTo(1);
    }

    /** The example of PRODUCT_REQUIREMENTS.md: 40%, 30%, 20% without a price, 10% cash. */
    @Test
    void withholdsTheExampleOfTheRequirementsForItsLowCoverage() {
        share("A", "0.40", "100", "101");
        share("B", "0.30", "200", "199");
        unlisted("C", "0.20");
        hold("TREPS", AssetClass.CASH, "0.10");

        Estimate estimate = calculate();

        assertThat(estimate.status()).isEqualTo(Status.WITHHELD);
        assertThat(estimate.reason()).isEqualTo(WithheldReason.LOW_COVERAGE);
        // 70 / 90
        assertThat(estimate.coverage()).isEqualByComparingTo("0.7777777777");
        assertThat(estimate.movement()).isNull();
        assertThat(estimate.pricedMovement()).isNull();
        assertThat(estimate.holdings()).hasSize(3);
    }

    /** A rose from 100 to 120 since the disclosure and B fell from 200 to 180, so A weighs more today. */
    @Test
    void movesTheWeightsToThePreviousClose() {
        share("A", "0.50", "120", "126");
        share("B", "0.40", "180", "171");
        hold("TREPS", AssetClass.CASH, "0.10");
        closes("A", "100", "B", "200");

        Estimate estimate = calculate();

        // 50 x 1.2 = 60, 40 x 0.9 = 36 and 10 are 106 in all. (60 x 5% - 36 x 5%) / 106 = 1.2 / 106 = 1.132075%.
        assertThat(estimate.movement()).isEqualByComparingTo("0.0113207547");
        assertThat(estimate.weightBasis()).isEqualTo(WeightBasis.UPDATED);
        assertThat(estimate.status()).isEqualTo(Status.COMPLETE);
        assertThat(estimate.holdings().getFirst().weight()).isEqualByComparingTo("0.5660377358");
        assertThat(estimate.cashWeight()).isEqualByComparingTo("0.0943396226");
    }

    @Test
    void assumesThatAnUnpricedShareAlsoGrewLikeTheOthers() {
        share("A", "0.50", "120", "126");
        share("B", "0.40", "180", "171");
        unlisted("C", "0.05");
        hold("TREPS", AssetClass.CASH, "0.05");
        closes("A", "100", "B", "200");

        Estimate estimate = calculate();

        // Priced 96, average growth 96 / 90, so C is 5.3333. The total is 106.3333 and the coverage 96 / 101.3333.
        assertThat(estimate.coverage()).isEqualByComparingTo("0.9473684210");
        // 1.2 / 106.3333 = 1.128527%, divided by the coverage.
        assertThat(estimate.pricedMovement()).isEqualByComparingTo("0.0112852665");
        assertThat(estimate.movement()).isEqualByComparingTo("0.0119122257");
    }

    @Test
    void scalesWeightsThatDoNotAddUpToOneHundredPercent() {
        share("A", "0.98", "100", "102");
        hold("TREPS", AssetClass.CASH, "0.04");
        hold("Net payables", AssetClass.CASH, "-0.03");

        // 98 / 99 x 2% = 1.979798%
        assertThat(calculate().movement()).isEqualByComparingTo("0.0197979798");
    }

    @ParameterizedTest(name = "{0} priced is {2}")
    @CsvSource({"0.9500, 0.0500, COMPLETE", "0.9499, 0.0501, PARTIAL", "0.8500, 0.1500, PARTIAL",
            "0.8499, 0.1501, WITHHELD"})
    void appliesTheCoverageLimits(String priced, String unpriced, Status expected) {
        share("A", priced, "100", "101");
        unlisted("B", unpriced);

        assertThat(calculate().status()).isEqualTo(expected);
    }

    @Test
    void withholdsWithoutAnyPrice() {
        unlisted("A", "0.95");
        hold("TREPS", AssetClass.CASH, "0.05");

        Estimate estimate = calculate();

        assertThat(estimate.reason()).isEqualTo(WithheldReason.LOW_COVERAGE);
        assertThat(estimate.coverage()).isEqualByComparingTo("0");
        assertThat(estimate.newestPriceAt()).isNull();
    }

    /** B is always 10%, so without it the coverage is 90%. */
    @Test
    void saysWhyAPriceCannotBeUsed() {
        share("A", "0.90", "100", "101");
        assertProblem(null, HoldingProblem.NO_ISIN, null);
        assertProblem("B", HoldingProblem.NOT_LISTED, null);
        assertProblem("B", HoldingProblem.NO_PRICE, new Quote("B", null, null, false, null));
        assertProblem("B", HoldingProblem.STALE_PRICE, quote("50", "51", PRICE_TIME, true));
        // The pre-open session at 09:08, and after the closing auction.
        assertProblem("B", HoldingProblem.STALE_PRICE, quote("50", "51", Instant.parse("2026-12-24T03:38:00Z"), false));
        assertProblem("B", HoldingProblem.STALE_PRICE, quote("50", "51", Instant.parse("2026-12-24T10:10:01Z"), false));
        assertProblem("B", HoldingProblem.NO_PREVIOUS_CLOSE, quote(null, "51", PRICE_TIME, false));
        assertProblem("B", HoldingProblem.LARGE_MOVE, quote("50", "39.99", PRICE_TIME, false));
        assertProblem("B", HoldingProblem.LARGE_MOVE, quote("50", "60.01", PRICE_TIME, false));
        ambiguous.add("B");
        assertProblem("B", HoldingProblem.AMBIGUOUS_ISIN, null);
    }

    @Test
    void usesAMoveOfExactlyTwentyPercent() {
        share("A", "1.00", "50", "60");

        assertThat(calculate().movement()).isEqualByComparingTo("0.2");
    }

    @Test
    void reportsAShareWithoutAWeightButLeavesItOutOfTheCoverage() {
        share("A", "1.00", "100", "101");
        share("B", null, "100", "150");

        Estimate estimate = calculate();

        assertThat(estimate.coverage()).isEqualByComparingTo("1");
        assertThat(estimate.movement()).isEqualByComparingTo("0.01");
        assertThat(estimate.holdings().get(1).problem()).isEqualTo(HoldingProblem.NO_WEIGHT);
    }

    @Test
    void doesNotUseAShareWhoseCloseOfTheDisclosureDayIsMissing() {
        share("A", "0.90", "100", "101");
        share("B", "0.10", "100", "101");
        closes("A", "100");

        assertThat(calculate().holdings().get(1).problem()).isEqualTo(HoldingProblem.NO_DISCLOSURE_CLOSE);
    }

    @ParameterizedTest(name = "ex-date {0}, changes shares {1}, closes stored {2}: usable {3}")
    @CsvSource({
            "2026-12-24, false, true, false",
            "2026-12-24, true, false, false",
            // A dividend of an earlier day is already in the previous close.
            "2026-12-10, false, true, true",
            // A split makes the close of the disclosure day incomparable, unless that close is not used.
            "2026-12-10, true, true, false",
            "2026-12-10, true, false, true",
            // Already in the disclosed portfolio.
            "2026-11-30, true, true, true"})
    void leavesOutSharesWithADisturbingCorporateAction(
            LocalDate exDate, boolean changesShares, boolean closesStored, boolean usable) {
        share("A", "0.90", "100", "101");
        share("B", "0.10", "100", "101");
        if (closesStored) {
            closes("A", "100", "B", "100");
        }
        actions.put("B", List.of(new Action(exDate, changesShares)));

        assertThat(calculate().holdings().get(1).problem())
                .isEqualTo(usable ? null : HoldingProblem.CORPORATE_ACTION);
    }

    @Test
    void withholdsWhenNobodySaysWhetherThereWereCorporateActions() {
        share("A", "1.00", "100", "101");
        known = List.of();
        assertThat(calculate().reason()).isEqualTo(WithheldReason.CORPORATE_ACTIONS_UNKNOWN);

        // Without closes of the disclosure day only today matters. With them, every day since the disclosure.
        known = List.of(new Period(TODAY, TODAY));
        assertThat(calculate().reason()).isNull();
        closes("A", "100");
        assertThat(calculate().reason()).isEqualTo(WithheldReason.CORPORATE_ACTIONS_UNKNOWN);
        known = List.of(new Period(DISCLOSED.plusDays(1), TODAY));
        assertThat(calculate().reason()).isNull();
    }

    @Test
    void withholdsAnUnsuitableFund() {
        share("A", "1.00", "100", "101");

        assertThat(calculate(new SchemeProfile(1, false, false)).reason()).isEqualTo(WithheldReason.NOT_OPEN_ENDED);
        assertThat(calculate(new SchemeProfile(1, true, true)).reason()).isEqualTo(WithheldReason.FUND_ENDED);
        assertThat(EquityMethod.calculate(FUND, null, snapshot(), SESSION).reason())
                .isEqualTo(WithheldReason.NO_PORTFOLIO);
    }

    @ParameterizedTest
    @CsvSource({"2026-11-09, ", "2026-11-08, PORTFOLIO_TOO_OLD"})
    void acceptsAPortfolioForFortyFiveDays(LocalDate day, WithheldReason expected) {
        share("A", "1.00", "100", "101");
        asOf = day;

        assertThat(calculate().reason()).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0} of {1}: {2}")
    @CsvSource({
            "0.05, FOREIGN_EQUITY, ", "0.0501, FOREIGN_EQUITY, TOO_MUCH_FOREIGN_EQUITY",
            "-0.05, DERIVATIVE, ", "-0.0501, DERIVATIVE, TOO_MANY_DERIVATIVES",
            "-0.0501, EQUITY, TOO_MANY_DERIVATIVES",
            "0.0501, OTHER, TOO_MUCH_UNCLASSIFIED", "0.0501, , TOO_MUCH_UNCLASSIFIED",
            "0.15, DEBT, ", "0.1501, DEBT, TOO_LITTLE_EQUITY"})
    void acceptsOnlyPortfoliosOfDomesticEquity(BigDecimal weight, AssetClass type, WithheldReason expected) {
        share("A", BigDecimal.ONE.subtract(weight.max(BigDecimal.ZERO)).toPlainString(), "100", "101");
        hold("Other", type, weight.toPlainString());

        assertThat(calculate().reason()).isEqualTo(expected);
    }

    /** Long and short positions must not cancel each other out. */
    @Test
    void addsUpDerivativesWithoutTheirSign() {
        share("A", "1.00", "100", "101");
        hold("Futures", AssetClass.DERIVATIVE, "0.03");
        hold("Short futures", AssetClass.DERIVATIVE, "-0.03");

        assertThat(calculate().reason()).isEqualTo(WithheldReason.TOO_MANY_DERIVATIVES);
    }

    @Test
    void keepsTheOldestAndNewestTimeOfThePricesThatWereUsed() {
        share("A", "0.50", "100", "101");
        share("B", "0.50", "100", "101");
        Instant earlier = PRICE_TIME.minusSeconds(600);
        quotes.put("B", quote("100", "101", earlier, false));

        assertThat(calculate().oldestPriceAt()).isEqualTo(earlier);
        assertThat(calculate().newestPriceAt()).isEqualTo(PRICE_TIME);
    }

    private void assertProblem(String isin, HoldingProblem expected, Quote quote) {
        DisclosedHolding holding = new DisclosedHolding("B", isin, AssetClass.EQUITY, null, new BigDecimal("0.10"));
        holdings.add(holding);
        if (quote == null) {
            quotes.remove("B");
        } else {
            quotes.put("B", quote);
        }
        Estimate estimate = calculate();
        assertThat(estimate.holdings().get(1).problem()).isEqualTo(expected);
        assertThat(estimate.holdings().get(1).contribution()).isNull();
        assertThat(estimate.coverage()).isEqualByComparingTo("0.9");
        // The average of the priced shares, so not 0.9%.
        assertThat(estimate.movement()).isEqualByComparingTo("0.01");
        holdings.remove(holding);
    }

    private void share(String isin, String weight, String previousClose, String price) {
        holdings.add(new DisclosedHolding(isin, isin, AssetClass.EQUITY, null,
                weight == null ? null : new BigDecimal(weight)));
        quotes.put(isin, quote(previousClose, price, PRICE_TIME, false));
    }

    private void unlisted(String isin, String weight) {
        hold(isin, AssetClass.EQUITY, weight);
    }

    private void hold(String name, AssetClass type, String weight) {
        holdings.add(new DisclosedHolding(name, name, type, null, new BigDecimal(weight)));
    }

    private void closes(String... isinsAndCloses) {
        Map<String, BigDecimal> day = new HashMap<>();
        for (int i = 0; i < isinsAndCloses.length; i += 2) {
            day.put(isinsAndCloses[i], new BigDecimal(isinsAndCloses[i + 1]));
        }
        closes = Map.of(DISCLOSED, day);
    }

    private static Quote quote(String previousClose, String price, Instant at, boolean stale) {
        return new Quote("DEMO", new BigDecimal(price), at, stale,
                previousClose == null ? null : new BigDecimal(previousClose));
    }

    private Snapshot snapshot() {
        return new Snapshot(new Reach(null, PRICE_TIME), quotes, ambiguous, closes,
                new CorporateActions(actions, known));
    }

    private Estimate calculate() {
        return calculate(FUND);
    }

    private Estimate calculate(SchemeProfile scheme) {
        return EquityMethod.calculate(scheme, new DisclosedPortfolio(7, asOf, null, holdings), snapshot(), SESSION);
    }
}
