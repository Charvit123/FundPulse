package com.fundpulse.ingestion.adapter.amfi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fundpulse.ingestion.adapter.amfi.AmfiNavFormat.Parsed;
import com.fundpulse.ingestion.source.NavSourceException;
import com.fundpulse.officialnav.api.NavRecord;
import com.fundpulse.officialnav.api.RejectedNav;
import com.fundpulse.officialnav.api.RejectedNav.Reason;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Rows are invented, in the layout of AMFI's file. */
class AmfiNavFormatTest {

    @Test
    void readsRowsAndSkipsHeadingsAndBlankLines() {
        String row = "900102;INF000X01029;INF000X01037;Demo Fund;Direct Plan;IDCW Option;28.9879;24-Dec-2026";
        Parsed parsed = AmfiNavFormat.parse("\uFEFF" + NavServer.file(row));

        assertThat(parsed.malformed()).isEmpty();
        assertThat(parsed.records()).containsExactly(new NavRecord("900102",
                Set.of("INF000X01029", "INF000X01037"), "28.9879", LocalDate.of(2026, 12, 24), row));
    }

    @Test
    void leavesTheValueAsPublishedAndMissingIsinsOut() {
        Parsed parsed = AmfiNavFormat.parse(NavServer.file(
                "900101;-;;Demo Fund;;; 10.5000 ;02-Jun-2015", "900102;-;-;Demo Fund;;;N.A.;24-Dec-2026"));

        assertThat(parsed.records()).extracting(NavRecord::value).containsExactly("10.5000", "N.A.");
        assertThat(parsed.records()).allSatisfy(nav -> assertThat(nav.isins()).isEmpty());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            900101;-;-;Demo Fund;;;10.5                    | 900101             | MALFORMED_ROW
            900101;-;-;Demo;Fund;;;10.5;24-Dec-2026        | 900101             | MALFORMED_ROW
            ABC;-;-;Demo Fund;;;10.5;24-Dec-2026           | ABC;-;-;Demo Fund;;;10.5;24-Dec-2026 | MALFORMED_ROW
            900101;-;-;Demo Fund;;;10.5;31-Feb-2026        | 900101             | INVALID_DATE
            900101;-;-;Demo Fund;;;10.5;2026-12-24         | 900101             | INVALID_DATE
            900101;-;-;Demo Fund;;;10.5;                   | 900101             | INVALID_DATE
            """)
    void setsAsideAnUnreadableRowAndKeepsTheOthers(String row, String key, Reason reason) {
        Parsed parsed = AmfiNavFormat.parse(
                NavServer.file(row, "900102;-;-;Demo Fund;;;10.5;24-Dec-2026"));

        assertThat(parsed.records()).extracting(NavRecord::schemeCode).containsExactly("900102");
        assertThat(parsed.malformed()).containsExactly(new RejectedNav(key, reason, row));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "<!DOCTYPE html><html><body>Maintenance</body></html>",
            "Scheme Code;Scheme Name;Net Asset Value;Date\n900101;Demo Fund;10.5;24-Dec-2026",
            "Scheme Code;ISIN Div Payout/ ISIN Growth;ISIN Div Reinvestment;Scheme Name;Plan;Option;Date;Net Asset Value"})
    void refusesAFileWithAnotherHeader(String file) {
        assertThatThrownBy(() -> AmfiNavFormat.parse(file))
                .isInstanceOf(NavSourceException.class).hasMessageContaining("expected header");
    }
}
