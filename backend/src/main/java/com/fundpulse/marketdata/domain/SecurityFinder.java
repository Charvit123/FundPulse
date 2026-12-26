package com.fundpulse.marketdata.domain;

import com.fundpulse.marketdata.api.SecurityLookup;
import com.fundpulse.marketdata.persistence.PriceRepository;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.util.Collection;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
class SecurityFinder implements SecurityLookup {

    private final DataProviders providers;
    private final PriceRepository repository;
    private final Clock clock;

    SecurityFinder(DataProviders providers, PriceRepository repository, Clock clock) {
        this.providers = providers;
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public Optional<Matches> byIsin(Collection<String> isins) {
        return providers.activePriceProvider()
                .filter(provider -> provider.allows(UsageRight.DISPLAY, MarketTime.dateOf(clock.instant())))
                .map(provider -> new Matches(provider, repository.symbolsByIsin(provider.code(), isins,
                        providers.displayable().stream().map(DataProvider::code).toList())));
    }
}
