package com.fundpulse.marketdata.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A stock's latest price with the close it is compared with.
 *
 * @param previousClose null when it is not known
 * @param changePercent null when changeUnavailable says why
 */
public record QuotedPrice(StockPrice price, BigDecimal previousClose, PreviousCloseSource source,
                          BigDecimal changePercent, ChangeUnavailable changeUnavailable) {

    /** @param sessionBefore the trading day before the price's own, or null when the calendar does not know it */
    static QuotedPrice of(StockPrice price, LocalDate sessionBefore) {
        if (price.previousClose() != null) {
            return new QuotedPrice(price, price.previousClose(), PreviousCloseSource.WITH_PRICE,
                    PriceChange.percent(price.lastPrice(), price.previousClose()), null);
        }
        // An older close would turn the change of several days into the change of one.
        if (price.earlierClose() == null || !price.earlierClose().date().equals(sessionBefore)) {
            return new QuotedPrice(price, null, null, null, ChangeUnavailable.NO_PREVIOUS_CLOSE);
        }
        BigDecimal close = price.earlierClose().close();
        BigDecimal percent = PriceChange.percent(price.lastPrice(), close);
        return PriceChange.isLarge(percent)
                ? new QuotedPrice(price, close, PreviousCloseSource.END_OF_DAY, null,
                        ChangeUnavailable.POSSIBLE_CORPORATE_ACTION)
                : new QuotedPrice(price, close, PreviousCloseSource.END_OF_DAY, percent, null);
    }

    public enum PreviousCloseSource {
        /** The provider sent it together with the price. */
        WITH_PRICE,
        /** The close of the session before, from the provider's end-of-day file. Not adjusted for corporate actions. */
        END_OF_DAY
    }

    public enum ChangeUnavailable {
        NO_PREVIOUS_CLOSE,
        /** More than 20% away from an unadjusted close, which a split or bonus issue would also cause. */
        POSSIBLE_CORPORATE_ACTION
    }
}
