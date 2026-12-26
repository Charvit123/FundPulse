package com.fundpulse.marketdata.domain;

import com.fundpulse.marketdata.api.ReferenceSeries;
import com.fundpulse.marketdata.persistence.ReferenceSeriesRepository;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
class ReferenceSeriesReader implements ReferenceSeries {

    private final DataProviders providers;
    private final ReferenceSeriesRepository repository;
    private final Clock clock;

    ReferenceSeriesReader(DataProviders providers, ReferenceSeriesRepository repository, Clock clock) {
        this.providers = providers;
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public Map<Long, TotalReturnLevels> totalReturnLevels(
            Collection<Long> benchmarkIds, LocalDate from, LocalDate to) {
        return repository.totalReturnLevels(benchmarkIds, from, to, usable());
    }

    @Override
    public Optional<RiskFreeRates> riskFreeRates(LocalDate from, LocalDate to) {
        return repository.riskFreeRates(from, to, usable());
    }

    private Map<String, DataProvider> usable() {
        LocalDate today = MarketTime.dateOf(clock.instant());
        return providers.displayable().stream()
                .filter(provider -> provider.allows(UsageRight.DERIVE, today))
                .collect(Collectors.toMap(DataProvider::code, Function.identity()));
    }
}
