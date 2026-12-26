package com.fundpulse.officialnav.api;

import com.fundpulse.sourcing.api.DataProvider;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * An official NAV, for calculations.
 *
 * @param published the same value exactly as published
 * @param source    its rights say whether figures may be calculated from it
 */
public record NavPoint(LocalDate date, BigDecimal value, String published, DataProvider source) {
}
