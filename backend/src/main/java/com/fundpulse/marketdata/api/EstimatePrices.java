package com.fundpulse.marketdata.api;

import com.fundpulse.sourcing.api.DataProvider;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Prices for estimates. Nothing is given out unless the provider's prices may be shown and used in calculations. */
public interface EstimatePrices {

    /** How far the prices of the active provider reach, or empty when there are none that may be used. */
    Optional<Reach> reach();

    /**
     * Reads everything at one moment, so that prices which arrive meanwhile are not mixed in.
     *
     * @param disclosureDays days for whose portfolios the closing prices are needed
     */
    Optional<Snapshot> read(Collection<String> isins, Collection<LocalDate> disclosureDays);

    /**
     * The same from the official closing prices of a finished session, or empty while they are not stored. Every price
     * then has the time at which the session ended.
     */
    Optional<Snapshot> readCloses(
            LocalDate tradeDate, Collection<String> isins, Collection<LocalDate> disclosureDays);

    /** @param pricesAsOf the newest time that the provider gives for any price */
    record Reach(DataProvider provider, Instant pricesAsOf) {
    }

    /**
     * @param quotes    by ISIN. A stock that the provider does not list is absent
     * @param ambiguous ISINs that several stocks have
     * @param closes    by disclosure day and ISIN: closes of the last session up to that day. A day is absent when the
     *                  provider's closes of that session are not stored
     */
    record Snapshot(Reach reach, Map<String, Quote> quotes, Set<String> ambiguous,
            Map<LocalDate, Map<String, BigDecimal>> closes, CorporateActions corporateActions) {
    }

    /**
     * @param price         null when the stock never had one; priceAt is then null, too
     * @param stale         much older than the newest price of the feed, or from an earlier day
     * @param previousClose close of the session before the price's own, or null when it is not known. Not adjusted for
     *                      corporate actions
     */
    record Quote(String symbol, BigDecimal price, Instant priceAt, boolean stale, BigDecimal previousClose) {
    }

    /**
     * @param byIsin only stocks that have any
     * @param known  periods for which a source says that its list is complete
     */
    record CorporateActions(Map<String, List<Action>> byIsin, List<Period> known) {

        /** Whether "no corporate action" really means that there was none. */
        public boolean areKnown(LocalDate from, LocalDate to) {
            return known.stream().anyMatch(period -> !period.from().isAfter(from) && !period.to().isBefore(to));
        }

        public List<Action> of(String isin) {
            return byIsin.getOrDefault(isin, List.of());
        }
    }

    /** @param changesShares false for a dividend, which leaves the number of shares as it is */
    record Action(LocalDate exDate, boolean changesShares) {
    }

    record Period(LocalDate from, LocalDate to) {
    }
}
