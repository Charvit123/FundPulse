package com.fundpulse.holdings.domain;

import com.fundpulse.holdings.api.IndustryChanges;
import com.fundpulse.holdings.domain.PortfolioChangeService.Comparison;
import java.util.List;
import org.springframework.stereotype.Service;

/** Offers the changes of {@link PortfolioChangeService} by industry to other modules. */
@Service
class IndustryChangeReader implements IndustryChanges {

    private final PortfolioChangeService service;

    IndustryChangeReader(PortfolioChangeService service) {
        this.service = service;
    }

    @Override
    public Compared latest(String schemeCode) {
        Comparison comparison = service.compare(schemeCode, null, null);
        if (comparison.changes() == null) {
            return new Compared(null, List.of(), List.of());
        }
        return new Compared(comparison.earlier().asOf(), comparison.changes().industries().stream()
                .map(change -> new IndustryChange(change.change(), change.name(), change.earlierWeight(),
                        change.laterWeight(), change.difference())).toList(), comparison.sources());
    }
}
