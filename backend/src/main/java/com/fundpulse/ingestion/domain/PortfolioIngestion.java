package com.fundpulse.ingestion.domain;

import com.fundpulse.holdings.api.DisclosureIssue;
import com.fundpulse.holdings.api.DisclosureIssue.Effect;
import com.fundpulse.holdings.api.HoldingsWriter;
import com.fundpulse.holdings.api.HoldingsWriter.Batch;
import com.fundpulse.holdings.api.HoldingsWriter.Change;
import com.fundpulse.holdings.api.HoldingsWriter.Source;
import com.fundpulse.holdings.api.HoldingsWriter.Stored;
import com.fundpulse.ingestion.api.PortfolioUpload;
import com.fundpulse.ingestion.api.Trigger;
import com.fundpulse.ingestion.persistence.DisclosureFiles;
import com.fundpulse.ingestion.persistence.DisclosureFiles.StoredFile;
import com.fundpulse.ingestion.persistence.IngestionRuns;
import com.fundpulse.ingestion.persistence.IngestionRuns.Outcome;
import com.fundpulse.ingestion.persistence.IngestionRuns.Status;
import com.fundpulse.ingestion.source.PortfolioFormat;
import com.fundpulse.ingestion.source.PortfolioFormat.PortfolioFile;
import com.fundpulse.ingestion.source.PortfolioFormat.UnreadableFileException;
import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.shared.api.ResourceNotFoundException;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Stores the portfolios of an uploaded file. The file itself is kept first, so that nothing is lost when it cannot be
 * read. A file that was already stored is read again, because a scheme that was unknown before may be known now.
 */
@Service
class PortfolioIngestion implements PortfolioUpload {

    static final String JOB = "PORTFOLIO_DISCLOSURE";
    private static final Duration LEASE = Duration.ofMinutes(10);

    private static final Logger log = LoggerFactory.getLogger(PortfolioIngestion.class);

    private final Map<String, PortfolioFormat> formats;
    private final DataProviders providers;
    private final HoldingsWriter holdings;
    private final IngestionRuns runs;
    private final DisclosureFiles files;
    private final TransactionTemplate transaction;
    private final Clock clock;

    PortfolioIngestion(List<PortfolioFormat> formats, DataProviders providers, HoldingsWriter holdings,
            IngestionRuns runs, DisclosureFiles files, TransactionTemplate transaction, Clock clock) {
        this.formats = formats.stream().collect(Collectors.toMap(PortfolioFormat::code, Function.identity()));
        this.providers = providers;
        this.holdings = holdings;
        this.runs = runs;
        this.files = files;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public Run store(Upload upload) {
        Source source = holdings.source(upload.provider()).orElse(null);
        PortfolioFormat format = source == null ? null : formats.get(source.fileFormat());
        if (format == null) {
            return Run.notStarted(Result.NOT_SUPPORTED,
                    "Portfolio files from " + upload.provider() + " are not supported.");
        }
        Instant now = clock.instant();
        boolean mayStore = providers.find(source.providerCode())
                .filter(provider -> provider.allows(UsageRight.STORE, MarketTime.dateOf(now))).isPresent();
        if (!mayStore) {
            return Run.notStarted(Result.NOT_PERMITTED,
                    "The right to store portfolios from " + source.providerCode() + " is not confirmed.");
        }
        OptionalLong started = runs.start(JOB, source.providerCode(), Trigger.OPERATOR, now, LEASE);
        if (started.isEmpty()) {
            return Run.notStarted(Result.ALREADY_RUNNING, "Another portfolio file is being stored.");
        }
        long runId = started.getAsLong();
        Run run = ingest(runId, source, format, upload, now);
        runs.finish(runId, outcome(run), clock.instant());
        log.info("Portfolio ingestion {} finished: {}, {}", runId, run.result(), run.message());
        return run;
    }

    @Override
    public Run readAgain(long fileId) {
        StoredFile file = files.find(fileId)
                .orElseThrow(() -> new ResourceNotFoundException("There is no portfolio file with this number."));
        if (file.replaced()) {
            // The newest reading of a day is shown, so an old file would hide a corrected one.
            throw new InvalidInputException("fileId",
                    "belongs to an older file than the portfolios in use. Upload it again if it is the right one");
        }
        return store(file.upload());
    }

    private Run ingest(long runId, Source source, PortfolioFormat format, Upload upload, Instant receivedAt) {
        try {
            long fileId = files.keep(source.providerCode(), sha256(upload.content()), upload.fileName(),
                    upload.content(), runId, receivedAt);
            PortfolioFile file = format.read(upload.content());
            return transaction.execute(status -> {
                HoldingsWriter.Result saved = holdings.save(new Batch(source, fileId, upload.sourceUrl(),
                        upload.publishedOn(), receivedAt, runId, file.portfolios()));
                List<DisclosureIssue> issues = new ArrayList<>(file.issues());
                issues.addAll(saved.issues());
                files.recordIssues(fileId, runId, issues);
                boolean complete = !saved.stored().isEmpty() && count(issues, Effect.PORTFOLIO_REJECTED) == 0;
                return new Run(complete ? Result.SUCCEEDED : Result.PARTIAL, runId,
                        summary(saved.stored(), issues), saved.stored(), issues);
            });
        } catch (UnreadableFileException e) {
            log.warn("Portfolio ingestion {} could not read the file", runId, e);
            return new Run(Result.FAILED, runId, e.getMessage(), List.of(), List.of());
        } catch (RuntimeException e) {
            log.error("Portfolio ingestion {} failed", runId, e);
            return new Run(Result.FAILED, runId, "Unexpected error. The server log has the details.",
                    List.of(), List.of());
        }
    }

    private static Outcome outcome(Run run) {
        Status status = switch (run.result()) {
            case SUCCEEDED -> Status.SUCCEEDED;
            case PARTIAL -> Status.PARTIAL;
            default -> Status.FAILED;
        };
        boolean failed = status == Status.FAILED;
        return new Outcome(status, failed ? 0 : 1, failed ? 1 : 0,
                run.portfolios().stream().mapToInt(Stored::holdings).sum(),
                (int) count(run.issues(), Effect.LINE_NOT_STORED), run.message());
    }

    private static String summary(List<Stored> stored, List<DisclosureIssue> issues) {
        return "Portfolios: " + count(stored, Change.ADDED) + " new, " + count(stored, Change.REVISED) + " revised, "
                + count(stored, Change.UNCHANGED) + " unchanged, " + count(issues, Effect.PORTFOLIO_REJECTED)
                + " rejected. Lines not stored: " + count(issues, Effect.LINE_NOT_STORED) + ". Sheets skipped: "
                + count(issues, Effect.SHEET_SKIPPED);
    }

    private static long count(List<Stored> stored, Change change) {
        return stored.stream().filter(portfolio -> portfolio.change() == change).count();
    }

    private static long count(List<DisclosureIssue> issues, Effect effect) {
        return issues.stream().filter(issue -> issue.reason().effect() == effect).count();
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java platform has SHA-256", e);
        }
    }
}
