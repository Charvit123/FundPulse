package com.fundpulse.admin.domain;

import com.fundpulse.admin.domain.AdminJob.Start;
import com.fundpulse.admin.domain.AuditLog.Action;
import com.fundpulse.admin.domain.AuditLog.Outcome;
import com.fundpulse.inav.api.EstimateOperations;
import com.fundpulse.ingestion.api.FundDataJob;
import com.fundpulse.ingestion.api.OfficialNavControl;
import com.fundpulse.ingestion.api.OfficialNavJob;
import com.fundpulse.ingestion.api.PortfolioUpload;
import com.fundpulse.ingestion.api.StockPriceControl;
import com.fundpulse.ingestion.api.StockPriceJobs;
import com.fundpulse.ingestion.api.Trigger;
import com.fundpulse.reconciliation.api.ReconciliationJob;
import com.fundpulse.shared.api.InvalidInputException;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Starts and pauses jobs for an operator. The jobs themselves refuse a second run at the same time and missing rights,
 * and repeating them adds no duplicates, so starting one again is always safe.
 */
@Service
public class JobOperations {

    /** Refusals and quick runs are answered with their result. A longer run goes on in the background. */
    private static final Duration LONGEST_WAIT = Duration.ofSeconds(8);
    private static final int RUNS_AT_ONCE = 4;

    private final StockPriceJobs prices;
    private final StockPriceControl priceControl;
    private final OfficialNavJob navs;
    private final OfficialNavControl navControl;
    private final FundDataJob fundData;
    private final EstimateOperations estimates;
    private final ReconciliationJob reconciliation;
    private final PortfolioUpload portfolios;
    private final AuditLog audit;
    private final ExecutorService executor = new ThreadPoolExecutor(0, RUNS_AT_ONCE, 1, TimeUnit.MINUTES,
            new SynchronousQueue<>(), Thread.ofPlatform().name("operator-run-", 1).factory());

    JobOperations(StockPriceJobs prices, StockPriceControl priceControl, OfficialNavJob navs,
            OfficialNavControl navControl, FundDataJob fundData, EstimateOperations estimates,
            ReconciliationJob reconciliation, PortfolioUpload portfolios, AuditLog audit) {
        this.prices = prices;
        this.priceControl = priceControl;
        this.navs = navs;
        this.navControl = navControl;
        this.fundData = fundData;
        this.estimates = estimates;
        this.reconciliation = reconciliation;
        this.portfolios = portfolios;
        this.audit = audit;
    }

    /** @throws InvalidInputException when the job takes no such input, or starts with an upload */
    public Answer start(Actor actor, AdminJob job, Days days) {
        if (job.start() == Start.UPLOAD) {
            throw new InvalidInputException("job", "starts with the upload of a file");
        }
        Map<String, LocalDate> given = days.given();
        given.keySet().stream().filter(name -> !job.inputs().contains(name)).findFirst().ifPresent(name -> {
            throw new InvalidInputException(name, "is not used by this job");
        });
        return run(actor, Action.RUN_JOB, job.name(), given, () -> switch (job) {
            case STOCK_PRICES -> answer(prices.fetchPrices(days.tradeDate()));
            case DAILY_STOCK_PRICES -> answer(prices.fetchDailyPrices(days.from(), days.to()));
            case OFFICIAL_NAV -> {
                OfficialNavJob.Run run = navs.run(Trigger.OPERATOR);
                yield new Answer(run.result().name(), run.runId(), run.message());
            }
            case FUND_DATA -> {
                FundDataJob.Run run = fundData.run(Trigger.OPERATOR);
                yield new Answer(run.result().name(), run.runId(), run.message());
            }
            case INDICATIVE_NAV -> new Answer(estimates.estimateNow(), null, null);
            case CLOSING_ESTIMATE -> new Answer(estimates.estimateFromCloses(), null, null);
            case RECONCILIATION -> {
                ReconciliationJob.Run run = reconciliation.run(days.from());
                yield new Answer(run.result().name(), run.runId(), run.message());
            }
            case STOCK_ISINS, PORTFOLIO_DISCLOSURE -> throw new IllegalStateException("Refused above");
        });
    }

    public Answer readPortfolioAgain(Actor actor, long fileId) {
        return run(actor, Action.READ_FILE_AGAIN, "portfolio file " + fileId, Map.of(), () -> {
            PortfolioUpload.Run run = portfolios.readAgain(fileId);
            return new Answer(run.result().name(), run.runId(), run.message());
        });
    }

    /** @param reason null to resume */
    @Transactional
    public void setPause(Actor actor, AdminJob job, String reason) {
        if (job.pausedWith() == null) {
            throw new InvalidInputException("job", "cannot be paused");
        }
        boolean isPrices = job.pausedWith().equals(AdminJob.STOCK_PRICES.name());
        if (reason == null) {
            audit.done(actor, Action.RESUME_JOB, job.pausedWith(), Map.of());
            if (isPrices) {
                priceControl.resume();
            } else {
                navControl.resume();
            }
        } else {
            audit.done(actor, Action.PAUSE_JOB, job.pausedWith(), Map.of("reason", reason));
            if (isPrices) {
                priceControl.pause(reason);
            } else {
                navControl.pause(reason);
            }
        }
    }

    private static Answer answer(StockPriceJobs.Run run) {
        return new Answer(run.result().name(), run.runId(), run.message());
    }

    private Answer run(Actor actor, Action action, String target, Map<String, ?> details, Supplier<Answer> work) {
        String requestId = MDC.get(AuditLog.REQUEST_ID);
        Future<Answer> future;
        try {
            future = executor.submit(() -> {
                try (var ignored = MDC.putCloseable(AuditLog.REQUEST_ID, requestId)) {
                    return audit.around(actor, action, target, details, work,
                            answer -> new Outcome(answer.result(), answer.runId()));
                }
            });
        } catch (RejectedExecutionException e) {
            return new Answer("BUSY", null, "Too many runs are in progress. Try again when one has ended.");
        }
        try {
            return future.get(LONGEST_WAIT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            return new Answer("RUNNING", null, "The run goes on in the background.");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            throw new IllegalStateException(e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Answer("RUNNING", null, "The run goes on in the background.");
        }
    }

    /** A run that is cut off here loses its lease later, and the next one takes over. */
    @PreDestroy
    void stop() throws InterruptedException {
        executor.shutdown();
        if (!executor.awaitTermination(20, TimeUnit.SECONDS)) {
            executor.shutdownNow();
        }
    }

    /** Null for a day that was not given. */
    public record Days(LocalDate tradeDate, LocalDate from, LocalDate to) {

        private Map<String, LocalDate> given() {
            Map<String, LocalDate> given = new TreeMap<>();
            putIfGiven(given, "tradeDate", tradeDate);
            putIfGiven(given, "from", from);
            putIfGiven(given, "to", to);
            return given;
        }

        private static void putIfGiven(Map<String, LocalDate> given, String name, LocalDate day) {
            if (day != null) {
                given.put(name, day);
            }
        }
    }

    /**
     * @param result  the job's own code, or RUNNING when it has not ended yet, or BUSY when it was not started
     * @param runId   null when nothing was started or the job has not ended
     * @param message what happened, or null
     */
    public record Answer(String result, Long runId, String message) {
    }
}
