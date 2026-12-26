package com.fundpulse.admin.domain;

import com.fundpulse.admin.domain.JobOverview.JobState;
import com.fundpulse.holdings.api.PortfolioMonitor;
import com.fundpulse.inav.api.EstimateMonitor;
import com.fundpulse.ingestion.api.OfficialNavControl;
import com.fundpulse.ingestion.api.StockPriceControl;
import com.fundpulse.shared.api.JobHistory.Status;
import com.fundpulse.sourcing.api.ProviderRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/** Everything that an operator should look at first: what needs attention, and how fresh and complete the data is. */
@Service
public class OperationsOverview {

    private final StockPriceControl prices;
    private final OfficialNavControl navs;
    private final PortfolioMonitor portfolios;
    private final EstimateMonitor estimates;
    private final JobOverview jobs;
    private final ProviderRegistry providers;
    private final Clock clock;

    OperationsOverview(StockPriceControl prices, OfficialNavControl navs, PortfolioMonitor portfolios,
            EstimateMonitor estimates, JobOverview jobs, ProviderRegistry providers, Clock clock) {
        this.prices = prices;
        this.navs = navs;
        this.portfolios = portfolios;
        this.estimates = estimates;
        this.jobs = jobs;
        this.providers = providers;
        this.clock = clock;
    }

    public Overview read() {
        StockPriceControl.Health priceHealth = prices.health();
        OfficialNavControl.Health navHealth = navs.health();
        PortfolioMonitor.Snapshot portfolioState = portfolios.snapshot();
        EstimateMonitor.Snapshot estimateState = estimates.snapshot();

        List<Problem> problems = new ArrayList<>();
        priceHealth.problems().forEach(problem -> problems.add(new Problem("STOCK_PRICES", problem.name())));
        navHealth.problems().forEach(problem -> problems.add(new Problem("OFFICIAL_NAV", problem.name())));
        if (portfolioState.sources() == 0) {
            problems.add(new Problem("PORTFOLIOS", "NO_SOURCES"));
        }
        if (portfolioState.overdue() > 0) {
            problems.add(new Problem("PORTFOLIOS", "PORTFOLIOS_OVERDUE"));
        }
        estimateState.problems().forEach(problem -> problems.add(new Problem("ESTIMATES", problem.name())));
        for (JobState job : jobs.jobs()) {
            if (job.crashed()) {
                problems.add(new Problem(job.job().name(), "SCHEDULE_CRASHED"));
            }
            if (job.lastRun() != null && job.lastRun().status() == Status.FAILED) {
                problems.add(new Problem(job.job().name(), "LAST_RUN_FAILED"));
            }
        }
        boolean demo = providers.all().stream().anyMatch(entry -> entry.inUse() && entry.provider().synthetic());
        return new Overview(clock.instant(), demo, problems, priceHealth, navHealth, portfolioState, estimateState);
    }

    /** @param demo whether the source in use is invented data */
    public record Overview(Instant checkedAt, boolean demo, List<Problem> problems, StockPriceControl.Health prices,
            OfficialNavControl.Health navs, PortfolioMonitor.Snapshot portfolios,
            EstimateMonitor.Snapshot estimates) {
    }

    /** @param area a kind of data, or the job */
    public record Problem(String area, String code) {
    }
}
