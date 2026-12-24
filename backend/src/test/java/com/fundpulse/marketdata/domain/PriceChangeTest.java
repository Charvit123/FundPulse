package com.fundpulse.marketdata.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PriceChangeTest {

    /** 1.00 / 3.00 is 33.3333...%; 1.00005% and 1.00015% fall halfway and round to the even digit. */
    @ParameterizedTest
    @CsvSource({
            "101.50, 100.00, 1.5000",
            "98.00, 100.00, -2.0000",
            "4.00, 3.00, 33.3333",
            "101.00005, 100, 1.0000",
            "101.00015, 100, 1.0002",
            "100, 100, 0.0000"})
    void matchesHandCalculatedValues(BigDecimal last, BigDecimal previous, String expected) {
        assertThat(PriceChange.percent(last, previous)).isEqualTo(new BigDecimal(expected));
    }

    @Test
    void isUnknownWithoutAPreviousClose() {
        assertThat(PriceChange.percent(BigDecimal.TEN, null)).isNull();
        assertThat(PriceChange.percent(BigDecimal.TEN, BigDecimal.ZERO)).isNull();
    }
}
