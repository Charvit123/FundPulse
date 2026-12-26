package com.fundpulse.inav.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.fund.api.SchemeProfile;
import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedHolding;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedPortfolio;
import com.fundpulse.inav.domain.Estimate.EstimatedHolding;
import com.fundpulse.marketdata.api.EstimatePrices.CorporateActions;
import com.fundpulse.marketdata.api.EstimatePrices.Period;
import com.fundpulse.marketdata.api.EstimatePrices.Quote;
import com.fundpulse.marketdata.api.EstimatePrices.Reach;
import com.fundpulse.marketdata.api.EstimatePrices.Snapshot;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;

/** Worked out by hand, like the examples in section 10 of EQ-1. All values are invented. */
class ContributionsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 24);
    private static final LocalDate DISCLOSED = LocalDate.of(2026, 11, 30);
    private static final Instant PRICE_TIME = Instant.parse("2026-12-24T05:30:00Z");
    private static final TradingSession SESSION = new TradingSession(TODAY, Instant.parse("2026-12-24T03:45:00Z"),
            Instant.parse("2026-12-24T10:00:00Z"), Instant.parse("2026-12-24T10:10:00Z"));

    private final List<DisclosedHolding> holdings = new ArrayList<>();
    private final Map<String, Quote> quotes = new HashMap<>();
    private Map<LocalDate, Map<String, BigDecimal>> closes = Map.of();

    /** 50% up 1%, 40% down 0.5%, 5% without a price, 5% cash. */
    @Test
    void addsUpToTheEstimateWithTheAssumedPart() {
        share("A", "0.50", "100", "101");
        share("B", "0.40", "200", "199");
        hold("C", AssetClass.EQUITY, "0.05");
        hold("TREPS", AssetClass.CASH, "0.05");
        Estimate estimate = estimate();

        Contributions parts = Contributions.of(estimate, estimate.holdings());

        assertThat(parts.positive()).isEqualByComparingTo("0.005");
        assertThat(parts.negative()).isEqualByComparingTo("-0.002");
        // 0.003 / (90 / 95) - 0.003 = 0.003 x 5 / 90
        assertThat(parts.assumed()).isEqualByComparingTo("0.0001666667");
        assertThat(parts.total()).isEqualByComparingTo("0.0031666667");
        assertThat(parts.movement()).isEqualByComparingTo("0.0031666667");
        assertThat(parts.difference()).isZero();
        // Two priced shares and one more.
        assertThat(parts.tolerance()).isEqualByComparingTo("0.0000000003");
        assertThat(parts.reconciles()).isTrue();
        // 0.003 / 0.90, and 5% that moved like it: 0.05 x 0.0033333 = 0.00016667.
        assertThat(parts.averageReturn()).isCloseTo(new BigDecimal("0.0033333333"), within("0.0000000001"));
        assertThat(parts.missingWeight()).isEqualByComparingTo("0.05");
    }

    /** A rose from 100 to 120 since the disclosure, and B fell from 200 to 180. The lines are 60, 36 and 10 of 106. */
    @Test
    void usesTheWeightOfThePreviousCloseAndKeepsTheDisclosedOne() {
        share("A", "0.50", "120", "126");
        share("B", "0.40", "180", "171");
        hold("TREPS", AssetClass.CASH, "0.10");
        closes = Map.of(DISCLOSED, Map.of("A", new BigDecimal("100"), "B", new BigDecimal("200")));
        Estimate estimate = estimate();

        Contributions parts = Contributions.of(estimate, estimate.holdings());

        EstimatedHolding first = parts.priced().getFirst();
        assertThat(first.disclosed()).isEqualByComparingTo("0.50");
        assertThat(first.weight()).isEqualByComparingTo("0.5660377358");
        assertThat(first.stockReturn()).isEqualByComparingTo("0.05");
        // 60 / 106 x 5%
        assertThat(first.contribution()).isEqualByComparingTo("0.0283018868");
        // -36 / 106 x 5%
        assertThat(parts.negative()).isEqualByComparingTo("-0.0169811321");
        assertThat(parts.assumed()).isZero();
        assertThat(parts.total()).isEqualByComparingTo("0.0113207547");
        assertThat(parts.reconciles()).isTrue();
    }

    @Test
    void ranksRisesAndFallsAndLeavesOutSharesThatDidNotMove() {
        share("Small rise", "0.10", "100", "101");
        share("Fall", "0.20", "100", "99");
        share("Flat", "0.20", "100", "100");
        share("Rise", "0.20", "100", "103");
        share("Small fall", "0.10", "100", "99.5");
        share("Middle rise", "0.20", "100", "101");
        Estimate estimate = estimate();

        Contributions parts = Contributions.of(estimate, estimate.holdings());

        assertThat(parts.priced()).extracting(EstimatedHolding::name)
                .containsExactly("Rise", "Middle rise", "Small rise", "Flat", "Small fall", "Fall");
        assertThat(parts.topPositive(2)).extracting(EstimatedHolding::name).containsExactly("Rise", "Middle rise");
        assertThat(parts.topNegative(5)).extracting(EstimatedHolding::name).containsExactly("Fall", "Small fall");
        // Small rise 0.10 x 1% and Flat.
        assertThat(parts.others(2)).satisfies(others -> {
            assertThat(others.holdings()).isEqualTo(2);
            assertThat(others.contribution()).isEqualByComparingTo("0.001");
        });
        assertThat(parts.others(25).holdings()).isEqualTo(1);
        assertThat(parts.others(25).contribution()).isZero();
    }

    /** Rises and falls that cancel out exactly. The shares still moved, and the unpriced one is assumed not to have. */
    @Test
    void handlesAMovementOfZero() {
        share("A", "0.50", "100", "102");
        share("B", "0.45", "100", "97.7777777777777778");
        hold("C", AssetClass.EQUITY, "0.05");
        Estimate estimate = estimate();

        Contributions parts = Contributions.of(estimate, estimate.holdings());

        assertThat(parts.movement()).isZero();
        assertThat(parts.positive()).isEqualByComparingTo("0.01");
        assertThat(parts.negative()).isEqualByComparingTo("-0.01");
        assertThat(parts.assumed()).isZero();
        assertThat(parts.reconciles()).isTrue();
    }

    @Test
    void listsMissingSharesByWeightAndThoseWithoutOneLast() {
        share("A", "0.90", "100", "101");
        holdings.add(new DisclosedHolding("No weight", "X", AssetClass.EQUITY, null, null));
        hold("Small", AssetClass.EQUITY, "0.04");
        hold("Large", AssetClass.EQUITY, "0.06");
        Estimate estimate = estimate();

        assertThat(Contributions.missing(estimate.holdings())).extracting(EstimatedHolding::name)
                .containsExactly("Large", "Small", "No weight");
        assertThat(Contributions.of(estimate, estimate.holdings()).missingWeight()).isEqualByComparingTo("0.10");
    }

    @Test
    void noticesSharesThatDoNotMatchTheEstimate() {
        share("A", "0.50", "100", "101");
        share("B", "0.50", "100", "102");
        Estimate estimate = estimate();

        assertThat(Contributions.of(estimate, estimate.holdings()).reconciles()).isTrue();
        assertThat(Contributions.of(estimate, estimate.holdings().subList(0, 1)).reconciles()).isFalse();
        assertThat(Contributions.of(estimate, List.of()).reconciles()).isFalse();
    }

    /** The tolerance is the limit at which a difference of rounding turns into an error. */
    @Test
    void acceptsADifferenceUpToTheTolerance() {
        share("A", "1.00", "100", "101");
        Estimate estimate = estimate();

        assertThat(withContribution(estimate, "0.0100000002").reconciles()).isTrue();
        assertThat(withContribution(estimate, "0.0100000003").reconciles()).isFalse();
    }

    /** Rounding many shares must never exceed the tolerance, whatever the coverage. The seed is fixed. */
    @Test
    void reconcilesForManyPortfolios() {
        Random random = new Random(12);
        int estimated = 0;
        for (int run = 0; run < 500; run++) {
            holdings.clear();
            quotes.clear();
            Map<String, BigDecimal> day = new HashMap<>();
            int shares = 1 + random.nextInt(120);
            for (int i = 0; i < shares; i++) {
                String weight = BigDecimal.valueOf(90_000 + random.nextInt(30_000))
                        .divide(BigDecimal.valueOf(100_000L * shares), 8, RoundingMode.HALF_EVEN).toPlainString();
                if (random.nextInt(20) == 0) {
                    hold("S" + i, AssetClass.EQUITY, weight);
                    continue;
                }
                double close = 10 + random.nextInt(500_000) / 100.0;
                share("S" + i, weight, decimal(close), decimal(close * (0.82 + random.nextInt(36) / 100.0)));
                day.put("S" + i, new BigDecimal(decimal(close * (0.7 + random.nextInt(60) / 100.0))));
            }
            closes = run % 2 == 0 ? Map.of() : Map.of(DISCLOSED, day);
            Estimate estimate = estimate();
            if (estimate.movement() != null) {
                estimated++;
                Contributions parts = Contributions.of(estimate, estimate.holdings());
                assertThat(parts.reconciles()).as("run %d differs by %s", run, parts.difference()).isTrue();
            }
        }
        assertThat(estimated).isGreaterThan(300);
    }

    private static Contributions withContribution(Estimate estimate, String contribution) {
        EstimatedHolding share = estimate.holdings().getFirst();
        return Contributions.of(estimate, List.of(new EstimatedHolding(share.name(), share.isin(), share.symbol(),
                share.industry(), share.disclosed(), share.weight(), share.price(), share.priceAt(), share.previousClose(),
                share.stockReturn(), new BigDecimal(contribution), null)));
    }

    private static Offset<BigDecimal> within(String value) {
        return Offset.offset(new BigDecimal(value));
    }

    private static String decimal(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_EVEN).toPlainString();
    }

    private void share(String isin, String weight, String previousClose, String price) {
        hold(isin, AssetClass.EQUITY, weight);
        quotes.put(isin, new Quote("DEMO", new BigDecimal(price), PRICE_TIME, false, new BigDecimal(previousClose)));
    }

    private void hold(String name, AssetClass type, String weight) {
        holdings.add(new DisclosedHolding(name, name, type, null, new BigDecimal(weight)));
    }

    private Estimate estimate() {
        Snapshot prices = new Snapshot(new Reach(null, PRICE_TIME), quotes, Set.of(), closes,
                new CorporateActions(Map.of(), List.of(new Period(LocalDate.MIN, LocalDate.MAX))));
        return EquityMethod.calculate(new SchemeProfile(1, true, false),
                new DisclosedPortfolio(7, DISCLOSED, null, holdings), prices, SESSION);
    }
}
