package com.fundpulse.performance.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The worked examples are in docs/FINANCIAL_CALCULATIONS.md section 8. */
class ReturnMathTest {

    @ParameterizedTest
    @CsvSource({
            // 112.50 / 100 = 1.125
            "100.00, 112.50, 12.5000",
            // 45 / 50 = 0.9
            "50, 45, -10.0000",
            // 30.1175 / 31.4089 = 0.95888427
            "31.4089, 30.1175, -4.1116",
            "10, 10.000, 0.0000"})
    void absoluteReturnIsEndOverStartMinusOne(String start, String end, String percent) {
        assertThat(percent(ReturnMath.absolute(decimal(start), decimal(end)))).isEqualTo(percent);
    }

    @ParameterizedTest
    @CsvSource({
            // 1.1 x 1.1 x 1.1 = 1.331, so three years of 365 days are exactly 10% a year
            "100, 133.1, 1095, 10.0000",
            // 0.9 x 0.9 x 0.9 = 0.729
            "100, 72.9, 1095, -10.0000",
            // One leap day more: 1.331 ^ (365 / 1096)
            "100, 133.1, 1096, 9.9904",
            // 1.8 ^ (365 / 1826)
            "20, 36, 1826, 12.4674",
            "25, 25, 3653, 0.0000"})
    void annualisedReturnUsesYearsOf365Days(String start, String end, long days, String percent) {
        assertThat(percent(ReturnMath.annualised(decimal(start), decimal(end), days))).isEqualTo(percent);
    }

    /** The expected values were calculated separately with 50 digits. */
    @ParameterizedTest
    @CsvSource({
            "10, 95.4312, 7306, 11.92942973", "10.5, 48.2371, 3653, 16.45678785", "20, 24, 1098, 6.24821307"})
    void fractionalPowerIsFarMoreAccurateThanTheShownDecimals(String start, String end, long days, String percent) {
        assertThat(ReturnMath.annualised(decimal(start), decimal(end), days).movePointRight(2))
                .isCloseTo(decimal(percent), Offset.offset(decimal("0.00000001")));
    }

    @ParameterizedTest
    @CsvSource({"0.0000005, 0.0000", "0.0000015, 0.0002", "-0.0000015, -0.0002", "0.1234567, 12.3457"})
    void percentagesAreRoundedHalfToEven(String fraction, String percent) {
        assertThat(percent(decimal(fraction))).isEqualTo(percent);
    }

    @Test
    void medianOfAnEvenCountIsHalfwayBetweenTheMiddleValues() {
        assertThat(ReturnMath.median(decimals("-1", "2", "7"))).isEqualByComparingTo("2");
        assertThat(ReturnMath.median(decimals("-1", "2", "7", "9"))).isEqualByComparingTo("4.5");
    }

    private static String percent(BigDecimal fraction) {
        return ReturnMath.percent(fraction).toPlainString();
    }

    private static BigDecimal decimal(String text) {
        return new BigDecimal(text);
    }

    private static List<BigDecimal> decimals(String... texts) {
        return Arrays.stream(texts).map(BigDecimal::new).toList();
    }
}
