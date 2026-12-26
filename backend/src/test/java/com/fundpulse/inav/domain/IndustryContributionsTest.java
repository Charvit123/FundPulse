package com.fundpulse.inav.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.inav.domain.Estimate.EstimatedHolding;
import com.fundpulse.inav.domain.IndustryContributions.Part;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Worked out by hand, like the example of SECT-1 in docs/FINANCIAL_CALCULATIONS.md. All values are invented. */
class IndustryContributionsTest {

    @Test
    void addsUpTheSharesOfEachIndustry() {
        IndustryContributions result = IndustryContributions.of(List.of(
                priced("Banks", "0.30", "0.0030"), priced("banks", "0.20", "-0.0010"),
                priced("Software", "0.25", "-0.0050"), priced(null, "0.04", "0.0004"),
                unpriced("Power", "0.05"), priced("Steel", "0.08", "0.0016"), unpriced("Steel", "0.08")));

        assertThat(result.complete()).isTrue();
        assertThat(result.industries()).extracting(Part::name)
                .containsExactly("Banks", "Steel", null, "Software", "Power");
        Part banks = result.industries().getFirst();
        assertThat(banks.priced()).isEqualTo(2);
        assertThat(banks.contribution()).isEqualByComparingTo("0.0020");
        // 0.20% of 50%
        assertThat(banks.averageReturn()).isEqualByComparingTo("0.004");
        // Only half of it has a price, so the average of that half says too little about the industry.
        Part steel = result.industries().get(1);
        assertThat(steel.contribution()).isEqualByComparingTo("0.0016");
        assertThat(steel.pricedWeight()).isEqualByComparingTo("0.08");
        assertThat(steel.weight()).isEqualByComparingTo("0.16");
        assertThat(steel.averageReturn()).isNull();
        // Without any price there is no contribution, which is not zero.
        Part power = result.industries().getLast();
        assertThat(power.contribution()).isNull();
        assertThat(power.unpriced()).isEqualTo(1);
    }

    @Test
    void givesNothingWhenTooManySharesHaveNoIndustry() {
        IndustryContributions result = IndustryContributions.of(
                List.of(priced("Banks", "0.90", "0.01"), priced(null, "0.06", "0.001")));
        assertThat(result.complete()).isFalse();
        assertThat(result.industries()).isEmpty();
    }

    private static EstimatedHolding priced(String industry, String weight, String contribution) {
        return new EstimatedHolding("Demo", "INE", "DEMO", industry, new BigDecimal(weight), new BigDecimal(weight),
                null, null, null, null, new BigDecimal(contribution), null);
    }

    private static EstimatedHolding unpriced(String industry, String weight) {
        return new EstimatedHolding("Demo", "INE", "DEMO", industry, new BigDecimal(weight), new BigDecimal(weight),
                null, null, null, null, null, HoldingProblem.NO_PRICE);
    }
}
