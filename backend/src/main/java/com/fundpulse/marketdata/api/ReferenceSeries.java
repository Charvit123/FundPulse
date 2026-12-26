package com.fundpulse.marketdata.api;

import com.fundpulse.sourcing.api.DataProvider;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;

/**
 * What the returns of a fund are measured against. Only from sources that may be shown and used in calculations. Days
 * without a value are never filled in.
 */
public interface ReferenceSeries {

    /** By benchmark. One without any level between the two days is absent. */
    Map<Long, TotalReturnLevels> totalReturnLevels(Collection<Long> benchmarkIds, LocalDate from, LocalDate to);

    /** Empty when no series is in use, or when it has no rate between the two days. */
    Optional<RiskFreeRates> riskFreeRates(LocalDate from, LocalDate to);

    /** @param byDay official closing levels, with dividends reinvested */
    record TotalReturnLevels(Map<LocalDate, BigDecimal> byDay, List<DataProvider> sources) {
    }

    /** @param byDay simple yearly rates for 365 days, as fractions */
    record RiskFreeRates(String name, NavigableMap<LocalDate, BigDecimal> byDay, DataProvider source) {
    }
}
