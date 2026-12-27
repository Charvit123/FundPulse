package com.fundpulse.holdings.domain;

import com.fundpulse.holdings.api.DisclosedPortfolios;
import com.fundpulse.holdings.persistence.HoldingsRepository;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class PortfolioReader implements DisclosedPortfolios {

    private final HoldingsRepository repository;
    private final DataProviders providers;
    private final Clock clock;

    PortfolioReader(HoldingsRepository repository, DataProviders providers, Clock clock) {
        this.repository = repository;
        this.providers = providers;
        this.clock = clock;
    }

    @Override
    public Map<Long, DisclosedPortfolio> latestBefore(Collection<Long> schemeIds, LocalDate day) {
        Map<String, DataProvider> usable = usable();
        Map<Long, Disclosure> latest = repository.latestBefore(schemeIds, day, usable.keySet());
        Map<Long, List<Holding>> holdings =
                repository.holdingsOf(latest.values().stream().map(Disclosure::id).toList());
        Map<Long, DisclosedPortfolio> portfolios = new HashMap<>();
        latest.forEach((scheme, disclosure) -> portfolios.put(scheme, new DisclosedPortfolio(disclosure.id(),
                disclosure.asOf(), usable.get(disclosure.providerCode()),
                holdings.getOrDefault(disclosure.id(), List.of()).stream().map(line -> new DisclosedHolding(
                        line.name(), line.isin(), line.assetClass(), line.industry(), line.weight())).toList())));
        return portfolios;
    }

    @Override
    public Map<Long, LatestPortfolio> latestDaysBefore(Collection<Long> schemeIds, LocalDate day) {
        Map<String, DataProvider> usable = usable();
        return repository.latestBefore(schemeIds, day, usable.keySet()).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> new LatestPortfolio(entry.getValue().asOf(),
                        usable.get(entry.getValue().providerCode()))));
    }

    @Override
    public Map<LocalDate, Set<String>> sharesSince(LocalDate day) {
        return repository.sharesSince(day, usable().keySet());
    }

    @Override
    public Missing whyMissing(long amcId) {
        return repository.sourceOfAmc(amcId)
                .map(source -> usable().containsKey(source) ? Missing.NOT_RECEIVED : Missing.NOT_PERMITTED)
                .orElse(Missing.AMC_NOT_COVERED);
    }

    private Map<String, DataProvider> usable() {
        LocalDate today = MarketTime.dateOf(clock.instant());
        return providers.displayable().stream()
                .filter(provider -> provider.allows(UsageRight.DERIVE, today))
                .collect(Collectors.toMap(DataProvider::code, Function.identity()));
    }
}
