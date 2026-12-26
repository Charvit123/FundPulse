package com.fundpulse.marketdata.domain;

import com.fundpulse.marketdata.api.SecurityEvent;
import com.fundpulse.marketdata.api.SecurityEvents;
import com.fundpulse.marketdata.api.SecurityHistory;
import com.fundpulse.marketdata.persistence.SecurityEventRepository;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.LocalDate;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
class SecurityHistoryReader implements SecurityHistory {

    private final DataProviders providers;
    private final SecurityEventRepository repository;
    private final Clock clock;

    SecurityHistoryReader(DataProviders providers, SecurityEventRepository repository, Clock clock) {
        this.providers = providers;
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public SecurityEvents events() {
        LocalDate today = MarketTime.dateOf(clock.instant());
        return new SecurityEvents(repository.of(providers.displayable().stream()
                        .filter(provider -> provider.allows(UsageRight.DERIVE, today))
                        .collect(Collectors.toMap(DataProvider::code, Function.identity())))
                .stream().collect(Collectors.groupingBy(SecurityEvent::isin)));
    }
}
