package com.fundpulse.holdings.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * One scheme's portfolio as a source states it, before any check of its content.
 *
 * @param titles      texts above the table, one of which should be the name of the scheme
 * @param asOf        the day the portfolio was held
 * @param statedTotal the grand total as a fraction of net assets, or null when the source gives none
 */
public record PortfolioRecord(
        String sheet, List<String> titles, LocalDate asOf, BigDecimal statedTotal, List<HoldingRecord> holdings) {
}
