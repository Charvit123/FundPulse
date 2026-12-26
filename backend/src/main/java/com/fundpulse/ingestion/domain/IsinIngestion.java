package com.fundpulse.ingestion.domain;

import com.fundpulse.ingestion.api.IsinUpload;
import com.fundpulse.ingestion.api.Trigger;
import com.fundpulse.ingestion.persistence.IngestionRuns;
import com.fundpulse.ingestion.persistence.IngestionRuns.Outcome;
import com.fundpulse.ingestion.persistence.IngestionRuns.Status;
import com.fundpulse.marketdata.api.MarketDataWriter;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.OptionalLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Stores an operator's list of ISINs, because NSE's price feed has none and holdings are matched by ISIN. */
@Service
class IsinIngestion implements IsinUpload {

    static final String JOB = "STOCK_ISINS";
    private static final Duration LEASE = Duration.ofMinutes(5);
    private static final int MAX_REPORTED = 100;

    private static final Logger log = LoggerFactory.getLogger(IsinIngestion.class);

    private final DataProviders providers;
    private final MarketDataWriter marketData;
    private final IngestionRuns runs;
    private final Clock clock;

    IsinIngestion(DataProviders providers, MarketDataWriter marketData, IngestionRuns runs, Clock clock) {
        this.providers = providers;
        this.marketData = marketData;
        this.runs = runs;
        this.clock = clock;
    }

    @Override
    public Run store(String sourceCode, byte[] content) {
        DataProvider prices = providers.activePriceProvider().orElse(null);
        if (prices == null) {
            return Run.notStarted(Result.NO_PROVIDER, "No source of stock prices is configured.");
        }
        Instant now = clock.instant();
        DataProvider source = providers.find(sourceCode).orElse(null);
        if (source == null || !source.allows(UsageRight.STORE, MarketTime.dateOf(now))) {
            return Run.notStarted(Result.NOT_PERMITTED,
                    "The right to store data from " + sourceCode + " is not confirmed.");
        }
        if (source.synthetic() && !prices.synthetic()) {
            return Run.notStarted(Result.NOT_PERMITTED, "Invented ISINs cannot be used with real prices.");
        }
        OptionalLong started = runs.start(JOB, source.code(), Trigger.OPERATOR, now, LEASE);
        if (started.isEmpty()) {
            return Run.notStarted(Result.ALREADY_RUNNING, "Another list of ISINs is being stored.");
        }
        long runId = started.getAsLong();
        Run run = ingest(runId, prices, source, content, now);
        Status status = switch (run.result()) {
            case SUCCEEDED -> Status.SUCCEEDED;
            case PARTIAL -> Status.PARTIAL;
            default -> Status.FAILED;
        };
        boolean failed = status == Status.FAILED;
        runs.finish(runId, new Outcome(status, failed ? 0 : 1, failed ? 1 : 0, run.accepted(), run.rejected(),
                run.message()), clock.instant());
        log.info("{} {} finished: {}, {}", JOB, runId, run.result(), run.message());
        return run;
    }

    private Run ingest(long runId, DataProvider prices, DataProvider source, byte[] content, Instant now) {
        try {
            IsinFile file = IsinFile.read(content);
            if (file.records().isEmpty()) {
                throw new IllegalArgumentException("The file has no usable rows.");
            }
            int withIsin = marketData.saveIsins(prices.code(), source.code(), file.records(), runId, now);
            int rejected = file.rejections().size();
            return new Run(rejected == 0 ? Result.SUCCEEDED : Result.PARTIAL, runId, file.records().size(), withIsin,
                    rejected, file.rejections().stream().limit(MAX_REPORTED).toList(),
                    file.records().size() + " rows stored, " + rejected + " rejected. " + withIsin
                            + " listed stocks have an ISIN.");
        } catch (IllegalArgumentException e) {
            return failed(runId, e.getMessage());
        } catch (RuntimeException e) {
            log.error("{} {} failed", JOB, runId, e);
            return failed(runId, "Unexpected error. The server log has the details.");
        }
    }

    private static Run failed(long runId, String message) {
        return new Run(Result.FAILED, runId, 0, 0, 0, List.of(), message);
    }
}
