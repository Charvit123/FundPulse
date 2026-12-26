package com.fundpulse.sector.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedHolding;
import com.fundpulse.sector.domain.SectorProfile.NoConcentration;
import com.fundpulse.sector.domain.SectorService.SectorFund;
import com.fundpulse.sector.domain.SectorService.SectorRow;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Worked out by hand, like the examples of SECT-1 in docs/FINANCIAL_CALCULATIONS.md. All values are invented. */
class SectorProfileTest {

    @Test
    void measuresHowMuchTheLargestSectorsHold() {
        SectorProfile profile = SectorProfile.of(List.of(share("Banks", "0.20"), share("banks ", "0.10"),
                share("Software", "0.25"), share("Steel", "0.15"), share("Power", "0.10"),
                hold(AssetClass.FOREIGN_EQUITY, "Software", "0.05"), hold(AssetClass.CASH, null, "0.15")));

        assertThat(profile.shares()).isEqualByComparingTo("0.85");
        assertThat(profile.unnamed()).isZero();
        assertThat(profile.concentration().sectors()).isEqualTo(4);
        assertThat(profile.concentration().largest()).isEqualByComparingTo("0.30");
        // 30 + 30 + 15
        assertThat(profile.concentration().topThree()).isEqualByComparingTo("0.75");
        assertThat(profile.unavailable()).isNull();
    }

    /** 76 of 80 is exactly 95%. */
    @Test
    void givesNoConcentrationWhenTooManySharesHaveNoSector() {
        SectorProfile enough = SectorProfile.of(List.of(share("Banks", "0.76"), share(null, "0.04")));
        assertThat(enough.concentration().largest()).isEqualByComparingTo("0.76");
        assertThat(enough.concentration().sectors()).isEqualTo(1);
        assertThat(enough.unnamed()).isEqualByComparingTo("0.04");

        SectorProfile tooFew = SectorProfile.of(List.of(share("Banks", "0.75"), share(null, "0.05")));
        assertThat(tooFew.concentration()).isNull();
        assertThat(tooFew.unavailable()).isEqualTo(NoConcentration.INDUSTRIES_INCOMPLETE);
        assertThat(tooFew.sectors()).hasSize(2);
    }

    @Test
    void saysWhenThereAreNoSharesOrNoWeights() {
        SectorProfile profile = SectorProfile.of(List.of(hold(AssetClass.CASH, null, "1"), share("Banks", null)));
        assertThat(profile.unavailable()).isEqualTo(NoConcentration.NO_SHARES);
        assertThat(profile.sharesWithoutWeight()).isEqualTo(1);
    }

    @Test
    void matchesSectorsByNameAndNeverFillsInZero() {
        List<SectorRow> rows = SectorService.rows(List.of(
                fund(share("Banks", "0.30"), share("Software", "0.10"), share(null, "0.02")),
                fund(share("BANKS", "0.18"), share("Information Technology", "0.35"), share(null, "0.05")),
                new SectorFund(null, null, 0, false, null, null, null)));

        assertThat(rows).extracting(SectorRow::name).containsExactly("Information Technology", "Banks", "Software");
        assertThat(rows.get(1).weights()).containsExactly(new BigDecimal("0.30"), new BigDecimal("0.18"), null);
        // Between the two funds that have a portfolio.
        assertThat(rows.get(1).spread()).isEqualByComparingTo("0.12");
        assertThat(rows.get(2).weights()).containsExactly(new BigDecimal("0.10"), null, null);
        assertThat(rows.get(2).spread()).isNull();
    }

    @Test
    void hasNoSpreadWithOnlyOnePortfolio() {
        assertThat(SectorService.rows(List.of(fund(share("Banks", "0.30")),
                new SectorFund(null, null, 0, false, null, null, null))).getFirst().spread()).isNull();
    }

    private static SectorFund fund(DisclosedHolding... holdings) {
        return new SectorFund(null, null, 0, false, null, SectorProfile.of(Arrays.asList(holdings)), null);
    }

    private static DisclosedHolding share(String sector, String weight) {
        return hold(AssetClass.EQUITY, sector, weight);
    }

    private static DisclosedHolding hold(AssetClass type, String sector, String weight) {
        return new DisclosedHolding("Demo", null, type, sector, weight == null ? null : new BigDecimal(weight));
    }
}
