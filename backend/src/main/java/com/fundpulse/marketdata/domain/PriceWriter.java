package com.fundpulse.marketdata.domain;

import com.fundpulse.marketdata.api.CorporateActionRecord;
import com.fundpulse.marketdata.api.DailyPriceRecord;
import com.fundpulse.marketdata.api.IsinRecord;
import com.fundpulse.marketdata.api.MarketDataWriter;
import com.fundpulse.marketdata.api.PriceRecord;
import com.fundpulse.marketdata.api.RejectedPrice;
import com.fundpulse.marketdata.api.RejectedPrice.Reason;
import com.fundpulse.marketdata.api.SecurityRecord;
import com.fundpulse.marketdata.persistence.CorporateActionRepository;
import com.fundpulse.marketdata.persistence.PriceRepository;
import com.fundpulse.marketdata.persistence.PriceRepository.IdentifiedPrice;
import com.fundpulse.shared.api.MarketTime;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PriceWriter implements MarketDataWriter {

    /** One price per security is kept for each interval, which limits growth to about 75 rows a day each. */
    private static final long INTERVAL_SECONDS = 300;

    private final PriceRepository repository;
    private final CorporateActionRepository corporateActions;

    PriceWriter(PriceRepository repository, CorporateActionRepository corporateActions) {
        this.repository = repository;
        this.corporateActions = corporateActions;
    }

    @Override
    @Transactional
    public List<SymbolChange> saveSecurities(
            String providerCode, LocalDate listedOn, List<SecurityRecord> securities) {
        Map<String, String> before = repository.symbolsByToken(providerCode);
        repository.upsertSecurities(providerCode, listedOn, securities);
        repository.applyIsins(providerCode);
        Map<String, String> after = repository.symbolsByToken(providerCode);
        return before.entrySet().stream()
                .filter(entry -> !entry.getValue().equals(after.get(entry.getKey())))
                .map(entry -> new SymbolChange(entry.getKey(), entry.getValue(), after.get(entry.getKey())))
                .sorted(Comparator.comparing(SymbolChange::from))
                .toList();
    }

    @Override
    @Transactional
    public int saveIsins(
            String priceProvider, String sourceCode, List<IsinRecord> isins, long ingestionRunId, Instant now) {
        repository.upsertIsins(priceProvider, sourceCode, isins, ingestionRunId, now);
        repository.applyIsins(priceProvider);
        PriceRepository.Counts counts = repository.counts(priceProvider, null);
        return Math.toIntExact(counts.listed() - counts.withoutIsin());
    }

    @Override
    @Transactional
    public List<RejectedPrice> saveDailyPrices(String providerCode, LocalDate tradeDate,
            List<DailyPriceRecord> prices, long ingestionRunId, Instant receivedAt) {
        Map<String, Long> ids = repository.securityIdsBySymbol(providerCode);
        List<RejectedPrice> rejected = new ArrayList<>();
        Map<Long, DailyPriceRecord> accepted = new LinkedHashMap<>();
        for (DailyPriceRecord price : prices) {
            Long securityId = ids.get(price.key());
            Reason problem = problemWith(price, securityId);
            if (problem == null && accepted.putIfAbsent(securityId, price) != null) {
                problem = Reason.DUPLICATE;
            }
            if (problem != null) {
                rejected.add(new RejectedPrice(price.key(), problem));
            }
        }
        repository.upsertDailyPrices(accepted, tradeDate, ingestionRunId, receivedAt);
        return rejected;
    }

    @Override
    @Transactional
    public void saveCorporateActions(String sourceCode, Collection<String> isins,
            List<CorporateActionRecord> actions, LocalDate from, LocalDate today) {
        corporateActions.replace(sourceCode, isins, actions, today);
        corporateActions.setKnown(sourceCode, from, today);
    }

    @Override
    @Transactional
    public void withdrawCorporateActions(String sourceCode) {
        corporateActions.setUnknown(sourceCode);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasDailyPrices(String providerCode, LocalDate tradeDate, Collection<String> isins) {
        return repository.hasDailyPrices(providerCode, tradeDate, isins);
    }

    private static Reason problemWith(DailyPriceRecord price, Long securityId) {
        if (securityId == null) {
            return Reason.UNKNOWN_SECURITY;
        }
        if (price.close().signum() <= 0) {
            return Reason.PRICE_NOT_POSITIVE;
        }
        return price.low() != null && price.high() != null && price.low().compareTo(price.high()) > 0
                ? Reason.INCONSISTENT_RANGE : null;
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
