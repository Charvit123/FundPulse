package com.fundpulse.inav.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.inav.api.MarketEstimates.SectorDay;
import com.fundpulse.inav.api.MarketEstimates.SectorMovement;
import com.fundpulse.inav.domain.SectorMovements.Part;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The examples of section 11 of EQ-1 in docs/FINANCIAL_CALCULATIONS.md. */
class SectorMovementsTest {

    /** Banks add 0.30 and 0.10 points with 30% and 10% of two funds: 0.40 / 40 = 1%. Average weight 20%. */
    @Test
    void addsUpTheSameSectorOfSeveralFunds() {
        SectorDay day = SectorMovements.of(List.of(
                part(1, "Banks", "0.30", "0.30", "0.0030"),
                part(1, "Software", "0.60", "0.60", "-0.0060"),
                part(2, "banks ", "0.10", "0.10", "0.0010"),
                part(2, "Steel", "0.80", "0.80", "0.0000")));

        assertThat(day.funds()).isEqualTo(2);
        assertThat(day.fundsLeftOut()).isZero();
        assertThat(day.sectors()).extracting(SectorMovement::name).containsExactly("Steel", "Software", "Banks");
        SectorMovement banks = day.sectors().getLast();
        assertThat(banks.movement()).isEqualByComparingTo("0.01");
        assertThat(banks.averageWeight()).isEqualByComparingTo("0.20");
        assertThat(banks.funds()).isEqualTo(2);
        assertThat(day.sectors().getFirst().movement()).isEqualByComparingTo("0");
    }

    /** 84% of the weight has a price in the first case, and 85% in the second. */
    @Test
    void givesNoMovementWhenTooLittleOfASectorHasAPrice() {
        assertThat(SectorMovements.of(List.of(part(1, "Banks", "1.00", "0.84", "0.0084"))).sectors().getFirst()
                .movement()).isNull();
        assertThat(SectorMovements.of(List.of(part(1, "Banks", "1.00", "0.85", "0.0085"))).sectors().getFirst()
                .movement()).isEqualByComparingTo("0.01");
    }

    /** 90 of 95% is less than 95% named. */
    @Test
    void leavesOutFundsThatNameTooFewSectors() {
        SectorDay day = SectorMovements.of(List.of(
                part(1, "Banks", "0.90", "0.90", "0.0090"),
                part(1, null, "0.05", "0.05", "0.0005"),
                part(2, "Banks", "0.95", "0.95", "-0.0095"),
                part(2, null, "0.01", "0.01", "0.0100")));

        assertThat(day.funds()).isEqualTo(1);
        assertThat(day.fundsLeftOut()).isEqualTo(1);
        assertThat(day.sectors()).singleElement().satisfies(sector ->
                assertThat(sector.movement()).isEqualByComparingTo("-0.01"));
    }

    @Test
    void isEmptyWithoutFunds() {
        assertThat(SectorMovements.of(List.of())).isEqualTo(new SectorDay(0, 0, List.of()));
    }

    private static Part part(long fund, String industry, String weight, String priced, String contribution) {
        return new Part(fund, industry, new BigDecimal(weight), new BigDecimal(priced), new BigDecimal(contribution));
    }
}
