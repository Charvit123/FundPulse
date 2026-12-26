package com.fundpulse.holdings.api;

import java.math.BigDecimal;

/**
 * One line of a disclosed portfolio. Everything except the row and its text can be null, but never both the name and
 * the ISIN. A figure that is missing or cannot be read is null, never zero.
 *
 * @param row         row in the source, counted from 1
 * @param statedIsin  the ISIN as written, which may be invalid
 * @param assetClass  null when the heading above the line is not known
 * @param section     that heading, in the source's words
 * @param industry    in the source's words
 * @param marketValue in rupees
 * @param weight      fraction of net assets. Negative for payables and short positions
 * @param weightText  as displayed in the source
 * @param sourceText  the whole line
 */
public record HoldingRecord(
        int row,
        String name,
        String statedIsin,
        AssetClass assetClass,
        String section,
        String industry,
        String rating,
        BigDecimal quantity,
        BigDecimal marketValue,
        BigDecimal weight,
        String weightText,
        String sourceText) {
}
