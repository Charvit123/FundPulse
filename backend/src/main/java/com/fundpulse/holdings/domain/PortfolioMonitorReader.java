package com.fundpulse.holdings.domain;

import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.holdings.api.DisclosedPortfolios;
import com.fundpulse.holdings.api.PortfolioMonitor;
import com.fundpulse.holdings.persistence.HoldingsRepository;
import com.fundpulse.holdings.persistence.HoldingsRepository.Reach;
import com.fundpulse.shared.api.MarketTime;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class PortfolioMonitorReader implements PortfolioMonitor {

    private final HoldingsRepository holdings;
    private final SchemePlans schemes;
    private final Clock clock;

    PortfolioMonitorReader(HoldingsRepository holdings, SchemePlans schemes, Clock clock) {
        this.holdings = holdings;
        this.schemes = schemes;
        this.clock = clock;
    }

    @Override
    public Snapshot snapshot() {
        LocalDate oldestCurrent =
                MarketTime.dateOf(clock.instant()).minusDays(DisclosedPortfolios.REPLACED_WITHIN_DAYS);
        Reach reach = holdings.reach(schemes.running().schemeIds(), oldestCurrent);
        return new Snapshot(reach.sources(), reach.latestAsOf(), reach.lastReceivedAt(), reach.schemes(),
                reach.current(), reach.withPortfolio() - reach.current(), reach.schemes() - reach.withPortfolio());
    }
}
