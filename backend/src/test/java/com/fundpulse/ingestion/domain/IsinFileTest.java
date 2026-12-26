package com.fundpulse.ingestion.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fundpulse.ingestion.api.IsinUpload.Reason;
import com.fundpulse.ingestion.api.IsinUpload.Rejection;
import com.fundpulse.marketdata.api.IsinRecord;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Symbols and ISINs are invented. */
class IsinFileTest {

    @Test
    void readsRowsWithSpacesByteOrderMarkAndWindowsLineEnds() {
        IsinFile file = read("\uFEFFSymbol,Series,ISIN\r\nABC, EQ ,ine000x01014\r\n\r\nABC,BE,INE000X01014\r\n");

        assertThat(file.records()).containsExactly(
                new IsinRecord("ABC", "EQ", "INE000X01014"), new IsinRecord("ABC", "BE", "INE000X01014"));
        assertThat(file.rejections()).isEmpty();
    }

    @Test
    void saysWhyALineCannotBeUsed() {
        IsinFile file = read("""
                symbol,series,isin
                ABC,EQ
                a b,EQ,INE000X01014
                ABC,EQ,INE000X01015
                ONE,EQ,INE000X01022
                TWO,EQ,INE000X01022
                XYZ,EQ,INE000X01014
                XYZ,EQ,INE000X01030
                GOOD,EQ,INE000X01048
                GOOD,EQ,INE000X01048
                """);

        assertThat(file.records()).containsExactly(new IsinRecord("GOOD", "EQ", "INE000X01048"));
        assertThat(file.rejections()).containsExactly(
                new Rejection(2, Reason.MALFORMED_ROW), new Rejection(3, Reason.INVALID_SYMBOL),
                new Rejection(4, Reason.INVALID_ISIN), new Rejection(5, Reason.CONFLICTING_ROWS),
                new Rejection(6, Reason.CONFLICTING_ROWS), new Rejection(7, Reason.CONFLICTING_ROWS),
                new Rejection(8, Reason.CONFLICTING_ROWS));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "isin,symbol,series\n", "PK\u0003\u0004"})
    void refusesOtherFiles(String content) {
        assertThatThrownBy(() -> read(content)).hasMessageContaining("symbol,series,isin");
    }

    private static IsinFile read(String content) {
        return IsinFile.read(content.getBytes(StandardCharsets.UTF_8));
    }
}
