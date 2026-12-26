package com.fundpulse.officialnav.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.fund.api.PlanIdentity;
import com.fundpulse.officialnav.api.NavRecord;
import com.fundpulse.officialnav.api.RejectedNav;
import com.fundpulse.officialnav.api.RejectedNav.Reason;
import com.fundpulse.officialnav.domain.NavChecks.Checked;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class NavChecksTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 24);
    private static final Map<String, PlanIdentity> PLANS = Map.of(
            "900101", new PlanIdentity(1, Set.of("INF000X01011")),
            "900102", new PlanIdentity(2, Set.of("INF000X01029", "INF000X01037")),
            "900103", new PlanIdentity(3, Set.of()));

    @ParameterizedTest
    @ValueSource(strings = {"31.4089", "10", "1002", "0.000001", "10.5000", "999999999999.999999"})
    void keepsEveryDigitOfThePublishedValue(String value) {
        ValidNav nav = check(nav("900101", value, TODAY)).valid().getFirst();

        assertThat(nav.sourceText()).isEqualTo(value);
        assertThat(nav.nav()).isEqualByComparingTo(value);
        assertThat(nav.planId()).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({
            "N.A., INVALID_VALUE", "-, INVALID_VALUE", "'', INVALID_VALUE", "-10.5, INVALID_VALUE",
            "'1,002.5', INVALID_VALUE", "1e3, INVALID_VALUE", "10.1234567, INVALID_VALUE",
            "1234567890123, INVALID_VALUE", "0, ZERO_VALUE", "0.0000, ZERO_VALUE"})
    void rejectsAValueThatIsNotAPrice(String value, Reason reason) {
        assertRejected(nav("900101", value, TODAY), reason);
    }

    @Test
    void rejectsImpossibleDates() {
        assertRejected(nav("900101", "10", TODAY.plusDays(1)), Reason.FUTURE_DATE);
        assertRejected(nav("900101", "10", LocalDate.of(1026, 12, 24)), Reason.INVALID_DATE);
    }

    @Test
    void rejectsUnknownSchemesAndOtherIsins() {
        assertRejected(nav("999999", "10", TODAY), Reason.UNKNOWN_SCHEME);
        assertRejected(nav("900101", "10", TODAY, "INF000X01052"), Reason.ISIN_MISMATCH);
    }

    @Test
    void acceptsAMatchingOrMissingIsin() {
        Checked checked = check(nav("900102", "10", TODAY, "INF000X01037"),
                nav("900103", "10", TODAY, "INF000X01052"), nav("900101", "10", TODAY));

        assertThat(checked.valid()).hasSize(3);
        assertThat(checked.rejected()).isEmpty();
    }

    @Test
    void countsRepeatedRowsOnceAndUsesNeitherOfTwoDifferentValues() {
        Checked checked = check(
                nav("900101", "10.50", TODAY), nav("900101", "10.5", TODAY),
                nav("900102", "20", TODAY), nav("900102", "21", TODAY), nav("900102", "19", TODAY.minusDays(1)));

        assertThat(checked.valid()).extracting(ValidNav::sourceText).containsExactly("10.50", "19");
        assertThat(checked.rejected()).extracting(RejectedNav::reason)
                .containsExactly(Reason.CONFLICTING_ROWS, Reason.CONFLICTING_ROWS);
    }

    private static void assertRejected(NavRecord record, Reason reason) {
        Checked checked = check(record);
        assertThat(checked.valid()).isEmpty();
        assertThat(checked.rejected()).containsExactly(
                new RejectedNav(record.schemeCode(), reason, record.sourceLine()));
    }

    private static Checked check(NavRecord... records) {
        return NavChecks.check(List.of(records), PLANS, TODAY);
    }

    private static NavRecord nav(String code, String value, LocalDate date, String... isins) {
        return new NavRecord(code, Set.of(isins), value, date, code + ";" + value + ";" + date);
    }
}
