package com.fundpulse.marketdata.domain;

import com.fundpulse.marketdata.api.MarketDataWriter;
import com.fundpulse.marketdata.api.PriceRecord;
import com.fundpulse.marketdata.api.RejectedPrice;
import com.fundpulse.marketdata.api.RejectedPrice.Reason;
import com.fundpulse.marketdata.api.SecurityRecord;
import com.fundpulse.marketdata.persistence.PriceRepository;
import com.fundpulse.marketdata.persistence.PriceRepository.IdentifiedPrice;
import com.fundpulse.shared.api.MarketTime;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PriceWriter implements MarketDataWriter {

    /** One price per security is kept for each interval, which limits growth to about 75 rows a day each. */
    private static final long INTERVAL_SECONDS = 300;

    private final PriceRepository repository;

    PriceWriter(PriceRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void saveSecurities(String providerCode, List<SecurityRecord> securities) {
        repository.upsertSecurities(providerCode, securities);
    }

    @Override
    @Transactional
    public List<RejectedPrice> savePrices(
            String providerCode, LocalDate tradeDate, List<PriceRecord> prices, long ingestionRunId, Instant receivedAt) {
        Map<String, Long> ids = repository.securityIdsByToken(providerCode);
        List<RejectedPrice> rejected = new ArrayList<>();
        Map<List<Object>, IdentifiedPrice> accepted = new HashMap<>();
        Instant newest = null;

        for (PriceRecord price : prices) {
            Long securityId = ids.get(price.token());
            Reason problem = problemWith(price, securityId, tradeDate);
            if (problem != null) {
                rejected.add(new RejectedPrice(price.token(), problem));
                continue;
            }
            Instant interval = intervalOf(price.sourceTime());
            accepted.merge(List.of(securityId, interval), new IdentifiedPrice(securityId, interval, price),
                    (a, b) -> b.record().sourceTime().isBefore(a.record().sourceTime()) ? a : b);
            if (newest == null || price.sourceTime().isAfter(newest)) {
                newest = price.sourceTime();
            }
        }
        if (newest != null) {
            repository.upsertPrices(accepted.values(), tradeDate, ingestionRunId, receivedAt);
            repository.advanceFeed(providerCode, new FeedState(tradeDate, newest, receivedAt));
        }
        return rejected;
    }

    private static Reason problemWith(PriceRecord price, Long securityId, LocalDate tradeDate) {
        if (securityId == null) {
            return Reason.UNKNOWN_SECURITY;
        }
        if (price.lastPrice().signum() <= 0) {
            return Reason.PRICE_NOT_POSITIVE;
        }
        return MarketTime.dateOf(price.sourceTime()).equals(tradeDate) ? null : Reason.WRONG_TRADE_DATE;
    }

    private static Instant intervalOf(Instant time) {
        return Instant.ofEpochSecond(Math.floorDiv(time.getEpochSecond(), INTERVAL_SECONDS) * INTERVAL_SECONDS);
    }
}
