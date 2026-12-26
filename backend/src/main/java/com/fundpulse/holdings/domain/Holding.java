package com.fundpulse.holdings.domain;

import com.fundpulse.holdings.api.AssetClass;
import java.math.BigDecimal;

/** A stored line of a portfolio. {@link com.fundpulse.holdings.api.HoldingRecord} explains the fields. */
public record Holding(String name, String isin, String statedIsin, AssetClass assetClass, String section,
        String industry, String rating, BigDecimal quantity, BigDecimal marketValue, BigDecimal weight,
        String weightText) {
}
