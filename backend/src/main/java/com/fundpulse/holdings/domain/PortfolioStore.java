package com.fundpulse.holdings.domain;

import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.holdings.api.HoldingsWriter;
import com.fundpulse.holdings.persistence.HoldingsRepository;
import com.fundpulse.holdings.persistence.HoldingsRepository.Current;
import com.fundpulse.shared.api.MarketTime;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PortfolioStore implements HoldingsWriter {

    private final SchemePlans plans;
    private final HoldingsRepository repository;

    PortfolioStore(SchemePlans plans, HoldingsRepository repository) {
        this.plans = plans;
        this.repository = repository;
    }

    @Override
    public Optional<Source> source(String providerCode) {
        return repository.source(providerCode);
    }

    @Override
    @Transactional
    public Optional<Source> connect(String providerCode, long amcId, String fileFormat) {
        return repository.connect(new Source(providerCode, amcId, fileFormat));
    }

    @Override
    @Transactional
    public Result save(Batch batch) {
        PortfolioChecks.Checked checked = PortfolioChecks.check(batch.portfolios(),
                plans.schemeNames(batch.source().amcId()), MarketTime.dateOf(batch.receivedAt()));
        List<Stored> stored = checked.valid().stream().map(portfolio -> new Stored(
                portfolio.record().sheet(), portfolio.schemeName(), portfolio.record().asOf(),
                portfolio.record().holdings().size(), store(portfolio, batch))).toList();
        return new Result(stored, checked.issues());
    }

    private Change store(ValidPortfolio portfolio, Batch batch) {
        Current current = repository.current(portfolio.schemeId(), portfolio.record().asOf()).orElse(null);
        if (current == null) {
            repository.insert(portfolio, 1, batch);
            return Change.ADDED;
        }
        if (current.fingerprint().equals(portfolio.fingerprint())) {
            return Change.UNCHANGED;
        }
        repository.supersede(current);
        repository.insert(portfolio, current.revision() + 1, batch);
        return Change.REVISED;
    }
}
