package com.fundpulse.overlap.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedHolding;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The first example is worked out in docs/FINANCIAL_CALCULATIONS.md. All holdings are invented. */
class PairOverlapTest {

    @Test
    void addsTheSmallerWeightOfEachCommonShare() {
        List<DisclosedHolding> first = List.of(share("A", "0.08"), share("B", "0.05"), share("C", "0.03"));
        List<DisclosedHolding> second = List.of(share("B", "0.07"), share("A", "0.02"), share("D", "0.09"));

        PairOverlap overlap = PairOverlap.between(first, second);
        // B 5% and A 2%
        assertThat(overlap.weight()).isEqualByComparingTo("0.07");
        assertThat(overlap.stocks()).extracting(PairOverlap.CommonStock::isin).containsExactly("B", "A");
        assertThat(overlap.stocks().getLast().firstWeight()).isEqualByComparingTo("0.08");
        assertThat(PairOverlap.between(second, first).weight()).isEqualByComparingTo("0.07");
    }

    @Test
    void isZeroWithoutCommonSharesAndTheEquityWeightForEqualPortfolios() {
        List<DisclosedHolding> portfolio = List.of(share("A", "0.6"), share("B", "0.3"));
        assertThat(PairOverlap.between(portfolio, List.of(share("C", "0.9"))).weight()).isEqualByComparingTo("0");
        assertThat(PairOverlap.between(portfolio, portfolio).weight()).isEqualByComparingTo("0.9");
    }

    @Test
    void countsOnlyIndianSharesWithAnIsin() {
        List<DisclosedHolding> portfolio = List.of(share("A", "0.1"),
                line("BOND", AssetClass.DEBT, "0.2"), line("US", AssetClass.FOREIGN_EQUITY, "0.2"),
                line("CASH", AssetClass.CASH, "0.2"), line("X", null, "0.2"), line(null, AssetClass.EQUITY, "0.1"));
        assertThat(PairOverlap.between(portfolio, portfolio).weight()).isEqualByComparingTo("0.1");
    }

    @Test
    void joinsLinesOfOneShareAndLeavesOutShortPositions() {
        List<DisclosedHolding> first = List.of(share("A", "0.03"), share("A", "0.04"), share("B", "-0.02"));
        List<DisclosedHolding> second = List.of(share("A", "0.10"), share("B", "0.05"));
        assertThat(PairOverlap.between(first, second).weight()).isEqualByComparingTo("0.07");
    }

    @Test
    void neverTreatsAMissingWeightAsZero() {
        PairOverlap overlap = PairOverlap.between(List.of(share("A", null), share("B", "0.1")),
                List.of(share("A", "0.2"), share("B", "0.1")));
        assertThat(overlap.weight()).isEqualByComparingTo("0.1");
        assertThat(overlap.withoutWeight()).isEqualTo(1);
    }

    @Test
    void hasNoPercentageWhenAPortfolioHasNoShares() {
        assertThat(PairOverlap.between(List.of(share("A", "0.9")), List.of(line("B", AssetClass.DEBT, "1")))
                .weight()).isNull();
    }

    private static DisclosedHolding share(String isin, String weight) {
        return line(isin, AssetClass.EQUITY, weight);
    }

    private static DisclosedHolding line(String isin, AssetClass type, String weight) {
        return new DisclosedHolding(isin, isin, type, null, weight == null ? null : new BigDecimal(weight));
    }
}
