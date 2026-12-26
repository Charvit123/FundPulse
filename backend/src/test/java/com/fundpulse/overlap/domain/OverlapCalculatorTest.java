package com.fundpulse.overlap.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedHolding;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedPortfolio;
import com.fundpulse.marketdata.api.SecurityEvent;
import com.fundpulse.marketdata.api.SecurityEvent.Kind;
import com.fundpulse.marketdata.api.SecurityEvents;
import com.fundpulse.overlap.api.PairOverlap;
import com.fundpulse.overlap.api.PairOverlap.CommonSector;
import com.fundpulse.overlap.api.PortfolioOverlaps.Fund;
import com.fundpulse.overlap.api.PortfolioOverlaps.OverlapUnavailable;
import com.fundpulse.overlap.domain.OverlapService.SharedStock;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The first example is worked out in docs/FINANCIAL_CALCULATIONS.md. All holdings are invented. */
class OverlapCalculatorTest {

    @Test
    void addsTheSmallerWeightOfEachCommonShare() {
        List<DisclosedHolding> first = List.of(share("A", "0.08"), share("B", "0.05"), share("C", "0.03"));
        List<DisclosedHolding> second = List.of(share("B", "0.07"), share("A", "0.02"), share("D", "0.09"));

        PairOverlap overlap = between(first, second);
        // B 5% and A 2%
        assertThat(overlap.weight()).isEqualByComparingTo("0.07");
        assertThat(overlap.stocks()).extracting(PairOverlap.CommonStock::isin).containsExactly("B", "A");
        assertThat(overlap.stocks().getLast().firstWeight()).isEqualByComparingTo("0.08");
        assertThat(between(second, first).weight()).isEqualByComparingTo("0.07");
        // The common shares are 13% of the first portfolio and 9% of the second.
        assertThat(overlap.firstInCommon()).isEqualByComparingTo("0.13");
        assertThat(overlap.secondInCommon()).isEqualByComparingTo("0.09");
    }

    @Test
    void isZeroWithoutCommonSharesAndTheEquityWeightForEqualPortfolios() {
        List<DisclosedHolding> portfolio = List.of(share("A", "0.6"), share("B", "0.3"));
        assertThat(between(portfolio, List.of(share("C", "0.9"))).weight()).isEqualByComparingTo("0");
        assertThat(between(portfolio, portfolio).weight()).isEqualByComparingTo("0.9");
    }

    @Test
    void countsOnlyIndianSharesWithAnIsin() {
        List<DisclosedHolding> portfolio = List.of(share("A", "0.1"),
                line("BOND", AssetClass.DEBT, "0.2"), line("US", AssetClass.FOREIGN_EQUITY, "0.2"),
                line("CASH", AssetClass.CASH, "0.2"), line("X", null, "0.2"), line(null, AssetClass.EQUITY, "0.1"));
        assertThat(between(portfolio, portfolio).weight()).isEqualByComparingTo("0.1");
    }

    @Test
    void joinsLinesOfOneShareAndLeavesOutShortPositions() {
        List<DisclosedHolding> first = List.of(share("A", "0.03"), share("A", "0.04"), share("B", "-0.02"));
        List<DisclosedHolding> second = List.of(share("A", "0.10"), share("B", "0.05"));
        assertThat(between(first, second).weight()).isEqualByComparingTo("0.07");
    }

    @Test
    void neverTreatsAMissingWeightAsZero() {
        PairOverlap overlap = between(List.of(share("A", null), share("B", "0.1")),
                List.of(share("A", "0.2"), share("B", "0.1")));
        assertThat(overlap.weight()).isEqualByComparingTo("0.1");
        assertThat(overlap.withoutWeight()).isEqualTo(1);
    }

    @Test
    void hasNoPercentageWhenAPortfolioHasNoShares() {
        assertThat(between(List.of(share("A", "0.9")), List.of(line("B", AssetClass.DEBT, "1")))
                .weight()).isNull();
    }

    @Test
    void addsTheSmallerWeightOfEachCommonIndustry() {
        List<DisclosedHolding> first = List.of(inIndustry("Banks", "0.20"), inIndustry("Banks", "0.10"),
                inIndustry("IT - Software", "0.15"), inIndustry("Steel", "0.05"), inIndustry(null, "0.10"));
        List<DisclosedHolding> second = List.of(inIndustry(" BANKS", "0.25"), inIndustry("it -  software", "0.18"),
                inIndustry("Computers", "0.10"), inIndustry(null, "0.10"));

        PairOverlap overlap = between(first, second);
        // Banks min(30, 25) and software min(15, 18). Two shares without an industry have nothing in common.
        assertThat(overlap.sectorWeight()).isEqualByComparingTo("0.40");
        assertThat(overlap.sectors()).extracting(CommonSector::name).containsExactly("Banks", "IT - Software");
        assertThat(between(first, List.of(inIndustry(null, "0.9"))).sectorWeight()).isNull();
        assertThat(between(first, List.of(inIndustry("Oil", "0.9"))).sectorWeight()).isEqualByComparingTo("0");
    }

    @Test
    void matchesAShareWithItsNewIsinOnlyFromTheDayItApplies() {
        SecurityEvents split = events(new SecurityEvent("OLD", Kind.ISIN_CHANGED, DAY, "NEW", null));
        List<DisclosedHolding> first = List.of(share("OLD", "0.05"));
        List<DisclosedHolding> second = List.of(share("NEW", "0.03"));

        PairOverlap overlap = OverlapCalculator.between(first, second, split, DAY);
        assertThat(overlap.weight()).isEqualByComparingTo("0.03");
        assertThat(overlap.stocks().getFirst().isin()).isEqualTo("NEW");
        assertThat(overlap.stocks().getFirst().events()).hasSize(1);
        assertThat(OverlapCalculator.between(first, second, split, DAY.minusDays(1)).weight())
                .isEqualByComparingTo("0");
        assertThat(between(first, second).weight()).isEqualByComparingTo("0");
    }

    @Test
    void addsUpSharesThatWereMerged() {
        SecurityEvents merger = events(new SecurityEvent("SMALL", Kind.MERGED, DAY, "BIG", null));
        assertThat(OverlapCalculator.between(List.of(share("SMALL", "0.02"), share("BIG", "0.05")),
                List.of(share("BIG", "0.10")), merger, DAY).weight()).isEqualByComparingTo("0.07");
    }

    /** The figure of a pair must be the same on every page, whatever other funds are beside it. */
    @Test
    void aThirdFundNeverChangesTheFigureOfAPair() {
        SecurityEvents split = events(new SecurityEvent("OLD", Kind.ISIN_CHANGED, DAY, "NEW", null));
        Fund first = fund("A", 1, DAY.minusDays(1), share("OLD", "0.05"));
        Fund second = fund("B", 2, DAY.minusDays(1), share("NEW", "0.05"));
        Fund third = fund("C", 3, DAY, share("NEW", "0.05"));
        OverlapCalculator calculator = new OverlapCalculator(() -> split);

        assertThat(calculator.pairs(List.of(first, second)).getFirst().overlap().weight()).isEqualByComparingTo("0");
        assertThat(calculator.pairs(List.of(first, second, third)))
                .extracting(pair -> pair.first() + pair.second() + " " + pair.overlap().weight())
                .containsExactly("AB 0", "AC 0.05", "BC 0.05");
    }

    @Test
    void saysWhyAPairHasNoPercentageAndMarksPlansOfOneFund() {
        Fund shares = fund("A", 1, DAY, share("X", "0.9"));
        Fund debt = fund("B", 2, DAY, line("Y", AssetClass.DEBT, "0.9"));
        OverlapCalculator calculator = new OverlapCalculator(() -> SecurityEvents.NONE);
        assertThat(calculator.pairs(List.of(shares, debt, new Fund("C", 1, null))))
                .extracting(pair -> pair.first() + pair.second() + " " + pair.unavailable() + " " + pair.sameFund())
                .containsExactly("AB " + OverlapUnavailable.NO_SHARES + " false",
                        "AC " + OverlapUnavailable.NO_PORTFOLIO + " true",
                        "BC " + OverlapUnavailable.NO_PORTFOLIO + " false");
    }

    @Test
    void listsSharesOfAtLeastTwoFundsWithEveryGapKept() {
        List<SharedStock> stocks = OverlapService.sharedStocks(Arrays.asList(
                portfolio(DAY, share("A", "0.01"), share("B", "0.30"), share("ONLY", "0.5")),
                null,
                portfolio(DAY, share("A", "0.02"), share("B", null)),
                portfolio(DAY, share("A", "0.03"))), SecurityEvents.NONE);

        assertThat(stocks).extracting(SharedStock::isin).containsExactly("A", "B");
        assertThat(stocks).extracting(SharedStock::heldBy).containsExactly(3, 2);
        // Without a portfolio, held without a weight, and not held are three different things.
        assertThat(stocks.getLast().held().get(1)).isNull();
        assertThat(stocks.getLast().held().get(2).weight()).isNull();
        assertThat(stocks.getLast().held().get(3)).isNull();
    }

    private static final LocalDate DAY = LocalDate.of(2026, 11, 30);

    private static PairOverlap between(List<DisclosedHolding> first, List<DisclosedHolding> second) {
        return OverlapCalculator.between(first, second, SecurityEvents.NONE, DAY);
    }

    private static SecurityEvents events(SecurityEvent event) {
        return new SecurityEvents(Map.of(event.isin(), List.of(event)));
    }

    private static Fund fund(String code, long scheme, LocalDate day, DisclosedHolding... holdings) {
        return new Fund(code, scheme, portfolio(day, holdings));
    }

    private static DisclosedPortfolio portfolio(LocalDate day, DisclosedHolding... holdings) {
        return new DisclosedPortfolio(1, day, null, List.of(holdings));
    }

    private static DisclosedHolding inIndustry(String industry, String weight) {
        return new DisclosedHolding("Demo", null, AssetClass.EQUITY, industry, new BigDecimal(weight));
    }

    private static DisclosedHolding share(String isin, String weight) {
        return line(isin, AssetClass.EQUITY, weight);
    }

    private static DisclosedHolding line(String isin, AssetClass type, String weight) {
        return new DisclosedHolding(isin, isin, type, null, weight == null ? null : new BigDecimal(weight));
    }
}
