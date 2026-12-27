package com.fundpulse.ingestion.domain;

import com.fundpulse.fund.api.FundWriter;
import com.fundpulse.fund.api.FundWriter.FundConflictException;
import com.fundpulse.fund.api.FundWriter.StoredFund;
import com.fundpulse.fund.api.FundWriter.StoredPlan;
import com.fundpulse.holdings.api.DisclosedPortfolios;
import com.fundpulse.holdings.api.DisclosedPortfolios.LatestPortfolio;
import com.fundpulse.holdings.api.DisclosureIssue;
import com.fundpulse.holdings.api.HoldingsWriter;
import com.fundpulse.holdings.api.HoldingsWriter.Batch;
import com.fundpulse.holdings.api.HoldingsWriter.Source;
import com.fundpulse.ingestion.api.FundDataJob;
import com.fundpulse.ingestion.api.Trigger;
import com.fundpulse.ingestion.persistence.DisclosureFiles;
import com.fundpulse.ingestion.persistence.IngestionRuns;
import com.fundpulse.ingestion.persistence.IngestionRuns.Outcome;
import com.fundpulse.ingestion.persistence.IngestionRuns.Status;
import com.fundpulse.ingestion.persistence.RejectedNavs;
import com.fundpulse.ingestion.source.FundDataException;
import com.fundpulse.ingestion.source.FundDataSource;
import com.fundpulse.ingestion.source.FundDataSource.Portfolio;
import com.fundpulse.ingestion.source.FundDataSource.Search;
import com.fundpulse.officialnav.api.NavBatch;
import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.officialnav.api.NavRecord;
import com.fundpulse.officialnav.api.OfficialNavReader;
import com.fundpulse.officialnav.api.OfficialNavWriter;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Follows a short list of funds at a source with a small daily limit. It asks only for what should exist by now and is
 * not stored yet, so a run that hits the limit is completed by a later one, and a repeated run costs nothing.
 */
@Service
class FundDataIngestion implements FundDataJob {

    static final String JOB = "FUND_DATA";
    static final String FILE_FORMAT = "API_ANSWER";

    private static final Duration LEASE = Duration.ofMinutes(10);
    /** Names, categories and plans change rarely. */
    private static final int DETAILS_KEPT_DAYS = 30;
    /** Fund houses have this many days after the end of a month to publish its portfolio. */
    private static final int PORTFOLIO_DUE_DAYS = 10;
    /** Recent NAVs are read again, so that a correction is noticed. It costs no extra request. */
    private static final int NAVS_READ_AGAIN_DAYS = 10;
    /** India's oldest NAVs at the source. It leaves out what the plan does not include. */
    private static final LocalDate FIRST_NAV = LocalDate.of(2006, 1, 1);

    private static final Logger log = LoggerFactory.getLogger(FundDataIngestion.class);

    private final FundDataSource source;
    private final DataProviders providers;
    private final FundWriter funds;
    private final OfficialNavReader navReader;
    private final OfficialNavWriter navWriter;
    private final DisclosedPortfolios portfolios;
    private final HoldingsWriter holdings;
    private final IngestionRuns runs;
    private final RejectedNavs rejections;
    private final DisclosureFiles files;
    private final TransactionTemplate transaction;
    private final FundDataIngestionSettings settings;
    private final Clock clock;

    FundDataIngestion(ObjectProvider<FundDataSource> source, DataProviders providers, FundWriter funds,
            OfficialNavReader navReader, OfficialNavWriter navWriter, DisclosedPortfolios portfolios,
            HoldingsWriter holdings, IngestionRuns runs, RejectedNavs rejections, DisclosureFiles files,
            TransactionTemplate transaction, FundDataIngestionSettings settings, Clock clock) {
        this.source = source.getIfAvailable();
        this.providers = providers;
        this.funds = funds;
        this.navReader = navReader;
        this.navWriter = navWriter;
        this.portfolios = portfolios;
        this.holdings = holdings;
        this.runs = runs;
        this.rejections = rejections;
        this.files = files;
        this.transaction = transaction;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public Run run(Trigger trigger) {
        DataProvider provider = providers.activeFundDataProvider().orElse(null);
        if (provider == null) {
            return new Run(Result.NO_PROVIDER, null, "No source of fund data is configured.");
        }
        Instant now = clock.instant();
        if (!provider.allows(UsageRight.STORE, MarketTime.dateOf(now))) {
            log.warn("The right to store data from {} is not confirmed, so nothing was fetched", provider.code());
            return new Run(Result.NOT_PERMITTED, null,
                    "The right to store data from " + provider.code() + " is not confirmed.");
        }
        if (isComplete(provider)) {
            return new Run(Result.NOTHING_TO_DO, null, "Everything that should be there by now is stored.");
        }
        OptionalLong started = runs.start(JOB, provider.code(), trigger, now, LEASE);
        if (started.isEmpty()) {
            return new Run(Result.ALREADY_RUNNING, null, "Another run is in progress.");
        }
        Work work = new Work(started.getAsLong(), provider);
        Outcome outcome = work.outcome();
        runs.finish(work.runId, outcome, clock.instant());
        log.info("{} {} finished: {}", JOB, work.runId, outcome);
        Result result = switch (outcome.status()) {
            case SUCCEEDED -> Result.SUCCEEDED;
            case PARTIAL -> Result.PARTIAL;
            case FAILED -> Result.FAILED;
        };
        return new Run(result, work.runId, outcome.message());
    }

    private boolean isComplete(DataProvider provider) {
        List<StoredFund> stored = funds.fundsFrom(provider.code());
        return settings.funds().stream().allMatch(name -> {
            StoredFund fund = named(stored, name);
            return fund != null && !needsDetails(fund) && fund.plans().stream().noneMatch(this::needsNav)
                    && !needsPortfolio(fund);
        });
    }

    private static StoredFund named(List<StoredFund> stored, String name) {
        return stored.stream().filter(fund -> fund.name().equalsIgnoreCase(name.strip())).findFirst().orElse(null);
    }

    private boolean needsDetails(StoredFund fund) {
        return fund.sourceAsOf().isBefore(today().minusDays(DETAILS_KEPT_DAYS));
    }

    private boolean needsNav(StoredPlan plan) {
        LocalDate latest = latestNav(plan);
        LocalDate expected = navReader.expectedDate();
        return latest == null || expected != null && latest.isBefore(expected);
    }

    private LocalDate latestNav(StoredPlan plan) {
        return navReader.newestFirst(plan.id(), today(), 1, 0).stream().findFirst().map(NavPoint::date).orElse(null);
    }

    private boolean needsPortfolio(StoredFund fund) {
        LocalDate due = YearMonth.from(today().minusDays(PORTFOLIO_DUE_DAYS)).minusMonths(1).atEndOfMonth();
        Map<Long, LatestPortfolio> latest =
                portfolios.latestDaysBefore(List.of(fund.schemeId()), today().plusDays(1));
        return !latest.containsKey(fund.schemeId()) || latest.get(fund.schemeId()).asOf().isBefore(due);
    }

    private LocalDate today() {
        return MarketTime.dateOf(clock.instant());
    }

    /** One run. A problem with one fund does not stop the others. */
    private final class Work {

        private final long runId;
        private final DataProvider provider;
        private final List<String> problems = new ArrayList<>();
        private int answers;
        private int accepted;
        private int rejected;

        private Work(long runId, DataProvider provider) {
            this.runId = runId;
            this.provider = provider;
        }

        private Outcome outcome() {
            try {
                // Details first, then NAVs, then portfolios: each step needs the one before it.
                settings.funds().forEach(name -> attempt(name, () -> details(name)));
                List<StoredFund> followed = funds.fundsFrom(provider.code()).stream()
                        .filter(fund -> settings.funds().stream().anyMatch(name -> named(List.of(fund), name) != null))
                        .toList();
                followed.forEach(fund -> fund.plans().stream().filter(FundDataIngestion.this::needsNav)
                        .forEach(plan -> attempt(fund.name(), () -> navs(fund, plan))));
                followed.stream().filter(FundDataIngestion.this::needsPortfolio)
                        .forEach(fund -> attempt(fund.name(), () -> portfolio(fund)));
            } catch (FundDataException e) {
                problems.addFirst(e.getMessage());
            } catch (RuntimeException e) {
                log.error("{} {} failed", JOB, runId, e);
                problems.addFirst("Unexpected error. The server log has the details.");
            }
            Status status = problems.isEmpty() ? Status.SUCCEEDED : answers > 0 ? Status.PARTIAL : Status.FAILED;
            return new Outcome(status, answers, problems.size(), accepted, rejected,
                    problems.isEmpty() ? null : String.join(" ", problems));
        }

        private void attempt(String fund, Runnable step) {
            if (!runs.renew(runId, clock.instant(), LEASE)) {
                throw new FundDataException("The run took too long and lost its lease.", true, null);
            }
            try {
                step.run();
            } catch (FundDataException e) {
                if (e.endsRun()) {
                    throw e;
                }
                problem(fund, e.getMessage());
            } catch (FundConflictException e) {
                problem(fund, e.getMessage());
            }
        }

        private void problem(String fund, String text) {
            log.warn("{} {}: {}: {}", JOB, runId, fund, text);
            problems.add(fund + ": " + text);
        }

        private void details(String name) {
            StoredFund stored = named(funds.fundsFrom(provider.code()), name);
            if (stored != null && !needsDetails(stored)) {
                return;
            }
            Search search = source.find(name.strip());
            answers++;
            if (search.fund() == null) {
                problem(name, "The source has no fund with exactly this name." + (search.similarNames().isEmpty() ? ""
                        : " Similar: " + String.join(", ", search.similarNames()) + "."));
                return;
            }
            funds.save(search.fund(), provider.code(), today(), runId);
            accepted++;
        }

        private void navs(StoredFund fund, StoredPlan plan) {
            LocalDate latest = latestNav(plan);
            List<NavRecord> records = source.navs(plan.schemeCode(),
                    latest == null ? FIRST_NAV : latest.minusDays(NAVS_READ_AGAIN_DAYS), today());
            answers++;
            if (records.isEmpty()) {
                problem(fund.name(), "No NAVs for the scheme code " + plan.schemeCode() + ".");
                return;
            }
            Instant receivedAt = clock.instant();
            transaction.executeWithoutResult(status -> {
                OfficialNavWriter.Result saved =
                        navWriter.save(new NavBatch(provider.code(), records, null, receivedAt, runId));
                rejections.record(provider.code(), saved.rejected(), runId, receivedAt);
                accepted += saved.accepted();
                rejected += saved.rejected().size();
            });
        }

        private void portfolio(StoredFund fund) {
            Portfolio found = source.latestPortfolio(fund.name()).orElse(null);
            answers++;
            if (found == null) {
                problem(fund.name(), "The source has no portfolio under this name.");
                return;
            }
            Source house = holdings.connect(provider.code(), fund.amcId(), FILE_FORMAT).orElse(null);
            if (house == null) {
                problem(fund.name(), "The portfolios of this fund house come from another source.");
                return;
            }
            Instant receivedAt = clock.instant();
            long fileId = files.keep(provider.code(), sha256(found.content()),
                    fund.name() + " " + YearMonth.from(found.record().asOf()) + ".json", found.content(), runId,
                    receivedAt);
            transaction.executeWithoutResult(status -> {
                HoldingsWriter.Result saved = holdings.save(new Batch(house, fileId, null, found.publishedOn(),
                        receivedAt, runId, List.of(found.record())));
                files.recordIssues(fileId, runId, saved.issues());
                saved.stored().forEach(portfolio -> accepted += portfolio.holdings());
                if (saved.stored().isEmpty()) {
                    problem(fund.name(), "The portfolio was rejected: " + saved.issues().stream()
                            .map(DisclosureIssue::reason).findFirst().orElseThrow() + ".");
                }
            });
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java platform has SHA-256", e);
        }
    }
}
