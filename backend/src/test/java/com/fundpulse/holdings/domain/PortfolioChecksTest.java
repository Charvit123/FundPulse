package com.fundpulse.holdings.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.DisclosureIssue;
import com.fundpulse.holdings.api.DisclosureIssue.Reason;
import com.fundpulse.holdings.api.HoldingRecord;
import com.fundpulse.holdings.api.PortfolioRecord;
import com.fundpulse.holdings.domain.PortfolioChecks.Checked;
import com.fundpulse.shared.api.Isin;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Funds, companies and ISINs are invented, apart from the published example ISIN US0378331005. */
class PortfolioChecksTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 24);
    private static final LocalDate DAY = LocalDate.of(2026, 11, 30);
    private static final Map<Long, String> SCHEMES = Map.of(1L, "Alpha Fund", 2L, "Super Alpha Fund");

    @ParameterizedTest
    @CsvSource({"0.9799, false", "0.98, true", "1.00, true", "1.02, true", "1.0201, false", "0, false"})
    void acceptsOnlyWeightsThatAddUp(String total, boolean accepted) {
        Checked checked = check(portfolio("Alpha Fund", DAY, line("INE000X01014", total)));
        assertThat(checked.valid()).hasSize(accepted ? 1 : 0);
        assertThat(checked.issues()).extracting(DisclosureIssue::reason)
                .isEqualTo(accepted ? List.of() : List.of(Reason.WEIGHTS_DO_NOT_ADD_UP));
    }

    @ParameterizedTest
    @CsvSource({"alpha  FUND, 1", "Super Alpha Fund, 2", "Alpha Fund II,", "Alpha,"})
    void matchesOnlyCompleteSchemeNames(String title, Long scheme) {
        Checked checked = check(portfolio(title, DAY, line("INE000X01014", "1")));
        assertThat(checked.valid()).extracting(ValidPortfolio::schemeId)
                .isEqualTo(scheme == null ? List.of() : List.of(scheme));
        if (scheme == null) {
            assertThat(checked.issues().getFirst().reason()).isEqualTo(Reason.UNKNOWN_SCHEME);
        }
    }

    @Test
    void refusesUnclearSchemesAndImpossibleDays() {
        PortfolioRecord both = new PortfolioRecord("S", List.of("Alpha Fund", "Super Alpha Fund"), DAY, null,
                List.of(line("INE000X01014", "1")));
        assertThat(check(both, portfolio("Alpha Fund", TODAY.plusDays(1), line("INE000X01014", "1")),
                portfolio("Alpha Fund", LocalDate.of(1963, 1, 1), line("INE000X01014", "1")),
                portfolio("Alpha Fund", DAY)).issues()).extracting(DisclosureIssue::reason).containsExactly(
                Reason.SCHEME_AMBIGUOUS, Reason.IMPLAUSIBLE_DATE, Reason.IMPLAUSIBLE_DATE, Reason.NO_HOLDINGS);
    }

    @Test
    void usesOnePortfolioWhenAFileRepeatsItAndNoneWhenTheyDiffer() {
        PortfolioRecord first = portfolio("Alpha Fund", DAY, line("INE000X01014", "0.6"), line("INE000X01022", "0.4"));
        PortfolioRecord reordered =
                portfolio("Alpha Fund", DAY, line("INE000X01022", "0.4"), line("INE000X01014", "0.60"));
        PortfolioRecord other = portfolio("Alpha Fund", DAY, line("INE000X01014", "0.5"), line("INE000X01022", "0.5"));

        assertThat(check(first, reordered).valid()).hasSize(1);
        assertThat(check(first, other).valid()).isEmpty();
        assertThat(check(first, other).issues()).extracting(DisclosureIssue::reason)
                .containsExactly(Reason.CONFLICTING_PORTFOLIOS, Reason.CONFLICTING_PORTFOLIOS);
    }

    @Test
    void keepsQuestionableLinesAndSaysWhatIsWrong() {
        HoldingRecord noName = new HoldingRecord(9, null, "INE000X01030", null, null, null, null, null, null, null,
                "^", "text");
        PortfolioRecord portfolio = new PortfolioRecord("S", List.of("Alpha Fund"), DAY, new BigDecimal("1.01"),
                List.of(line("INE000X01014", "0.5"), line("INE000X01014", "0.3"), line("INE000X01015", "0.2"), noName,
                        line(null, null)));
        Checked checked = check(portfolio);

        assertThat(checked.valid().getFirst().record().holdings()).hasSize(5);
        assertThat(checked.issues()).extracting(DisclosureIssue::reason, DisclosureIssue::row).containsExactly(
                tuple(Reason.TOTAL_DIFFERS, null), tuple(Reason.REPEATED_ISIN, 5), tuple(Reason.REPEATED_ISIN, 5),
                tuple(Reason.INVALID_ISIN, 5), tuple(Reason.MISSING_NAME, 9), tuple(Reason.UNKNOWN_ASSET_CLASS, 9),
                tuple(Reason.WEIGHT_NOT_A_NUMBER, 9), tuple(Reason.MISSING_WEIGHT, 5));
    }

    @ParameterizedTest
    @CsvSource({"US0378331005, US0378331005", "' ine000x 01014 ', INE000X01014", "INE000X01015,", "INE000X0101,",
            "N.A.,", "US0378331050,"})
    void checksIsins(String text, String expected) {
        assertThat(Isin.valid(text)).isEqualTo(expected);
    }

    private static Checked check(PortfolioRecord... portfolios) {
        return PortfolioChecks.check(List.of(portfolios), SCHEMES, TODAY);
    }

    private static PortfolioRecord portfolio(String title, LocalDate day, HoldingRecord... lines) {
        return new PortfolioRecord("S", List.of("Statement", title), day, null, List.of(lines));
    }

    private static HoldingRecord line(String isin, String weight) {
        return new HoldingRecord(5, "Demo", isin, AssetClass.EQUITY, null, null, null, null, null,
                weight == null ? null : new BigDecimal(weight), weight, "text");
    }
}
