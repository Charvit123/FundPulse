package com.fundpulse.holdings.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.holdings.api.PortfolioFigures.Position;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedHolding;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** All holdings are invented. */
class PortfolioFiguresTest {

    private final List<DisclosedHolding> holdings = new ArrayList<>();

    @Test
    void addsTheTenLargestPositions() {
        // 1% to 12%. The ten largest are 3% to 12%, together 75%.
        for (int i = 1; i <= 12; i++) {
            hold("S" + i, "ISIN" + i, AssetClass.EQUITY, "Banks", new BigDecimal(i).movePointLeft(2).toString());
        }
        hold("TREPS", null, AssetClass.CASH, null, "0.22");

        PortfolioFigures figures = figures();
        assertThat(figures.topTen()).isEqualByComparingTo("0.75");
        // 8% to 12%
        assertThat(figures.topFive()).isEqualByComparingTo("0.50");
        assertThat(figures.largest()).isEqualByComparingTo("0.12");
        assertThat(figures.top()).hasSize(10).first().extracting(Position::name).isEqualTo("S12");
        assertThat(figures.lines()).isEqualTo(13);
        assertThat(figures.securities()).isEqualTo(12);
    }

    @Test
    void joinsLinesByIsinButNeverByName() {
        hold("Demo Bank", "A", AssetClass.EQUITY, null, "0.04");
        hold("Demo Bank (locked in)", "A", AssetClass.EQUITY, null, "0.03");
        hold("Demo Unlisted", null, AssetClass.EQUITY, null, "0.02");
        hold("Demo Unlisted", null, AssetClass.EQUITY, null, "0.01");

        PortfolioFigures figures = figures();
        assertThat(figures.securities()).isEqualTo(3);
        assertThat(figures.largest()).isEqualByComparingTo("0.07");
        assertThat(figures.equityWithoutIsin()).isEqualByComparingTo("0.03");
    }

    @Test
    void leavesOutCashAndDerivativesButNotUnknownKinds() {
        hold("Futures", null, AssetClass.DERIVATIVE, null, "0.5");
        hold("Net receivables", null, AssetClass.CASH, null, "0.4");
        hold("Unknown", null, null, null, "0.1");
        assertThat(figures().top()).extracting(Position::name).containsExactly("Unknown");
    }

    @Test
    void countsLinesWithoutAWeightInsteadOfTreatingThemAsZero() {
        hold("A", "A", AssetClass.EQUITY, "Banks", null);
        PortfolioFigures figures = figures();
        assertThat(figures.linesWithoutWeight()).isEqualTo(1);
        assertThat(figures.largest()).isNull();
        assertThat(figures.topTen()).isNull();
        assertThat(figures.industries()).isEmpty();
    }

    @Test
    void addsIndustriesOfSharesInTheFundHousesWords() {
        hold("A", "A", AssetClass.EQUITY, "Banks", "0.2");
        hold("B", "B", AssetClass.EQUITY, "banks ", "0.1");
        hold("C", "C", AssetClass.FOREIGN_EQUITY, "Software", "0.25");
        hold("D", "D", AssetClass.EQUITY, null, "0.05");
        hold("E", "E", AssetClass.DEBT, "Banks", "0.4");
        assertThat(figures().industries()).extracting(industry -> industry.name() + " " + industry.weight())
                .containsExactly("Banks 0.3", "Software 0.25", "null 0.05");
    }

    private PortfolioFigures figures() {
        return PortfolioFigures.of(holdings);
    }

    private void hold(String name, String isin, AssetClass type, String industry, String weight) {
        holdings.add(new DisclosedHolding(name, isin, type, industry, weight == null ? null : new BigDecimal(weight)));
    }
}
