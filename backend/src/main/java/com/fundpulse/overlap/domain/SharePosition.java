package com.fundpulse.overlap.domain;

import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedHolding;
import com.fundpulse.marketdata.api.SecurityEvent;
import com.fundpulse.marketdata.api.SecurityEvents;
import com.fundpulse.marketdata.api.SecurityEvents.Trace;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * One Indian share in a portfolio.
 *
 * @param weight null when the weight of any of its lines is not known
 * @param events what happened to it up to the day of the comparison
 */
record SharePosition(String name, BigDecimal weight, List<SecurityEvent> events) {

    /**
     * One position for each ISIN that was valid on a day, because a file can list a share twice. Short positions are
     * not holdings.
     */
    static Map<String, SharePosition> of(List<DisclosedHolding> holdings, SecurityEvents events, LocalDate day) {
        Map<String, SharePosition> shares = new HashMap<>();
        holdings.stream()
                .filter(holding -> holding.assetClass() == AssetClass.EQUITY && holding.isin() != null)
                .forEach(holding -> {
                    Trace trace = events.trace(holding.isin(), day);
                    shares.merge(trace.isin(), new SharePosition(holding.name(), holding.weight(), trace.passed()),
                            SharePosition::plus);
                });
        shares.values().removeIf(share -> share.weight() != null && share.weight().signum() <= 0);
        return shares;
    }

    static List<SecurityEvent> events(Stream<SharePosition> shares) {
        return shares.flatMap(share -> share.events().stream()).distinct().toList();
    }

    private SharePosition plus(SharePosition other) {
        return new SharePosition(name != null ? name : other.name,
                weight == null || other.weight == null ? null : weight.add(other.weight),
                events(Stream.of(this, other)));
    }
}
