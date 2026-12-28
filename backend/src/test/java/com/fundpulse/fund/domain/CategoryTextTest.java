package com.fundpulse.fund.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CategoryTextTest {

    @ParameterizedTest
    @CsvSource({
            "Open Ended Schemes(Equity Scheme - Flexi Cap Fund), OPEN_ENDED, Equity Scheme, Flexi Cap Fund",
            "Open Ended Schemes(Equity Schemes - Flexi Cap Fund), OPEN_ENDED, Equity Scheme, Flexi Cap Fund",
            "Open Ended Schemes ( Debt Scheme - Banking - PSU Fund ), OPEN_ENDED, Debt Scheme, Banking - PSU Fund",
            "Close Ended Schemes(Income), CLOSE_ENDED, , Income",
            "Interval Fund Schemes(Income), INTERVAL, , Income",
            "Flexi Cap Fund, , , Flexi Cap Fund"})
    void readsTheParts(String text, SchemeStructure structure, String group, String name) {
        assertThat(CategoryText.of(text)).isEqualTo(new CategoryText(structure, group, name));
    }
}
