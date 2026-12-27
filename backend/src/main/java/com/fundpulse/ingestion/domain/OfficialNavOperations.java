package com.fundpulse.ingestion.domain;

import com.fundpulse.ingestion.api.OfficialNavControl;
import com.fundpulse.ingestion.api.StockPriceControl.JobState;
import com.fundpulse.ingestion.api.StockPriceControl.Pause;
import com.fundpulse.ingestion.persistence.IngestionRuns;
import com.fundpulse.ingestion.persistence.IngestionRuns.History;
import com.fundpulse.officialnav.api.NavMonitor;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
class OfficialNavOperations implements OfficialNavControl {

    private static final int REPEATED = 3;

    private final NavMonitor monitor;
    private final IngestionRuns runs;
    private final DataProviders providers;
    private final Clock clock;

    OfficialNavOperations(NavMonitor monitor, IngestionRuns runs, DataProviders providers, Clock clock) {
        this.monitor = monitor;
        this.runs = runs;
        this.providers = providers;
        this.clock = clock;
    }

    @Override
    public Health health() {
        LocalDate today = MarketTime.dateOf(clock.instant());
        Pause pause = runs.pause(OfficialNavIngestion.JOB).orElse(null);
        NavMonitor.Snapshot navs = monitor.snapshot();
        List<Problem> problems = new ArrayList<>();
        addIf(problems, Problem.PAUSED, pause != null);
        DataProvider provider = providers.activeNavProvider().orElse(null);
        String job = OfficialNavIngestion.JOB;
        if (provider == null) {
            // One source can also deliver the NAVs together with the funds.
            provider = providers.activeFundDataProvider().orElse(null);
            job = FundDataIngestion.JOB;
        }
        if (provider == null) {
            problems.addFirst(Problem.NO_PROVIDER);
            return new Health(problems, null, null, pause, navs, null);
        }

        History history = runs.history(job, provider.code());
        addIf(problems, Problem.STORE_RIGHT_NOT_CONFIRMED, !provider.allows(UsageRight.STORE, today));
        addIf(problems, Problem.DISPLAY_RIGHT_NOT_CONFIRMED, !provider.allows(UsageRight.DISPLAY, today));
        addIf(problems, Problem.RIGHTS_END_SOON, provider.rightsEndOn() != null
                && provider.rightsEndOn().isBefore(today.plusDays(StockPriceOperations.RIGHTS_WARNING_DAYS)));
        addIf(problems, Problem.REPEATED_FAILURES, history.failuresInARow() >= REPEATED);
        boolean late = navs.expectedDate() != null && navs.upToDate() < navs.plans();
        addIf(problems, Problem.NAVS_LATE, late && navs.upToDate() == 0);
        addIf(problems, Problem.SOME_NAVS_MISSING, late && navs.upToDate() > 0);
        // This job has no wait after failures, so there is no time of a next attempt.
        return new Health(problems, provider.code(), provider.rightsEndOn(), pause, navs,
                new JobState(history.lastStartedAt(), history.lastSuccessAt(), history.failuresInARow(), null));
    }

    @Override
    public Optional<Pause> currentPause() {
        return runs.pause(OfficialNavIngestion.JOB);
    }

    @Override
    public void pause(String reason) {
        runs.setPause(OfficialNavIngestion.JOB, reason, clock.instant());
    }

    @Override
    public void resume() {
        runs.clearPause(OfficialNavIngestion.JOB);
    }

    private static void addIf(List<Problem> problems, Problem problem, boolean present) {
        if (present) {
            problems.add(problem);
        }
    }
}
