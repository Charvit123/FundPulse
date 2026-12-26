package com.fundpulse.holdings.api;

import com.fundpulse.sourcing.api.DataProvider;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** The industries of a fund's latest portfolio beside those of the one before it. */
public interface IndustryChanges {

    /**
     * The same figures as the changes between two portfolios, from sources whose data may be shown and used in
     * calculations.
     *
     * @throws com.fundpulse.shared.api.ResourceNotFoundException for a code that is unknown or may not be shown
     */
    Compared latest(String schemeCode);

    /** @param earlier null, with an empty list, when there is no earlier portfolio */
    record Compared(LocalDate earlier, List<IndustryChange> industries, List<DataProvider> sources) {
    }

    /**
     * @param name          null for shares whose industry is not given
     * @param earlierWeight fraction of net assets, or null when no line of the earlier portfolio has a weight for it
     * @param difference    null unless both weights are known
     */
    record IndustryChange(Change change, String name, BigDecimal earlierWeight, BigDecimal laterWeight,
            BigDecimal difference) {
    }
}
