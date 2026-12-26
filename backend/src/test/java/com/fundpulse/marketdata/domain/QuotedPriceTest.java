package com.fundpulse.marketdata.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.marketdata.domain.QuotedPrice.ChangeUnavailable;
import com.fundpulse.marketdata.domain.QuotedPrice.PreviousCloseSource;
import com.fundpulse.marketdata.domain.StockPrice.DailyClose;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Friday 18 December 2026 is the session before Monday 21 December. */
class QuotedPriceTest {

    private static final LocalDate FRIDAY = LocalDate.of(2026, 12, 18);
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 21);

    @Test
    void prefersThePreviousCloseThatCameWithThePrice() {
        QuotedPrice quoted = QuotedPrice.of(price("110", "100", new DailyClose(FRIDAY, new BigDecimal("50"))), FRIDAY);

        assertThat(quoted.previousClose()).isEqualByComparingTo("100");
        assertThat(quoted.source()).isEqualTo(PreviousCloseSource.WITH_PRICE);
        assertThat(quoted.changePercent()).isEqualByComparingTo("10");
    }

    /** 20% is the widest normal price band. Halving is what a 1:1 bonus issue does. */
    @ParameterizedTest
    @CsvSource({"101.50, 1.5000", "120, 20.0000", "80, -20.0000", "120.01, ", "50, "})
    void usesTheCloseOfTheSessionBeforeUnlessACorporateActionMayExplainTheMove(String last, BigDecimal percent) {
        QuotedPrice quoted = QuotedPrice.of(price(last, null, new DailyClose(FRIDAY, new BigDecimal("100"))), FRIDAY);

        assertThat(quoted.previousClose()).isEqualByComparingTo("100");
        assertThat(quoted.source()).isEqualTo(PreviousCloseSource.END_OF_DAY);
        assertThat(quoted.changePercent()).isEqualTo(percent);
        assertThat(quoted.changeUnavailable())
                .isEqualTo(percent == null ? ChangeUnavailable.POSSIBLE_CORPORATE_ACTION : null);
    }

    @Test
    void neverUsesAnOlderClose() {
        StockPrice price = price("101", null, new DailyClose(FRIDAY.minusDays(1), new BigDecimal("100")));

        for (QuotedPrice quoted : new QuotedPrice[] {QuotedPrice.of(price, FRIDAY), QuotedPrice.of(price, null),
                QuotedPrice.of(price("101", null, null), FRIDAY)}) {
            assertThat(quoted.previousClose()).isNull();
            assertThat(quoted.changePercent()).isNull();
            assertThat(quoted.changeUnavailable()).isEqualTo(ChangeUnavailable.NO_PREVIOUS_CLOSE);
        }
    }

    private static StockPrice price(String last, String previousClose, DailyClose earlier) {
        return new StockPrice("ABC", "EQ", "ABC (test)", null, MONDAY, Instant.parse("2026-12-21T05:00:00Z"),
                new BigDecimal(last), previousClose == null ? null : new BigDecimal(previousClose), earlier, null);
    }
}
