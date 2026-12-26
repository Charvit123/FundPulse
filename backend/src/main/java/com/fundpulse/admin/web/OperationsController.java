package com.fundpulse.admin.web;

import com.fundpulse.admin.domain.Actor;
import com.fundpulse.admin.domain.AdminJob;
import com.fundpulse.admin.domain.AuditEntry;
import com.fundpulse.admin.domain.AuditLog;
import com.fundpulse.admin.domain.JobOperations;
import com.fundpulse.admin.domain.JobOperations.Answer;
import com.fundpulse.admin.domain.JobOperations.Days;
import com.fundpulse.admin.domain.JobOverview;
import com.fundpulse.admin.domain.JobOverview.JobState;
import com.fundpulse.admin.domain.JobOverview.RunPage;
import com.fundpulse.admin.domain.OperationalMetrics;
import com.fundpulse.admin.domain.OperationalMetrics.Metrics;
import com.fundpulse.admin.domain.OperationsOverview;
import com.fundpulse.admin.domain.OperationsOverview.Overview;
import com.fundpulse.ingestion.api.RejectedData;
import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.JobHistory.JobRun;
import com.fundpulse.shared.api.JobHistory.Status;
import com.fundpulse.shared.api.PageInfo;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Health, jobs, their runs, rejected data and the audit log. Not part of the public API description. */
@Hidden
@RestController
@RequestMapping(AdminSecurityConfiguration.PATH)
class OperationsController {

    private final OperationsOverview overview;
    private final OperationalMetrics metrics;
    private final JobOverview jobs;
    private final JobOperations operations;
    private final RejectedData rejected;
    private final AuditLog audit;

    OperationsController(OperationsOverview overview, OperationalMetrics metrics, JobOverview jobs,
            JobOperations operations, RejectedData rejected, AuditLog audit) {
        this.overview = overview;
        this.metrics = metrics;
        this.jobs = jobs;
        this.operations = operations;
        this.rejected = rejected;
        this.audit = audit;
    }

    @GetMapping("/overview")
    Overview overview() {
        return overview.read();
    }

    @GetMapping("/metrics")
    Metrics metrics() {
        return metrics.read();
    }

    @GetMapping("/jobs")
    JobList jobs() {
        return new JobList(jobs.jobs());
    }

    /** Answers with the result, or with RUNNING after a few seconds. The run then goes on. */
    @PostMapping("/jobs/{job}/runs")
    Answer start(@AuthenticationPrincipal Actor actor, @PathVariable AdminJob job,
            @RequestBody(required = false) Days days) {
        return operations.start(actor, job, days == null ? new Days(null, null, null) : days);
    }

    @PutMapping("/jobs/{job}/schedule")
    JobList schedule(@AuthenticationPrincipal Actor actor, @PathVariable AdminJob job,
            @RequestBody @Valid Schedule schedule) {
        operations.setPause(actor, job, schedule.pauseReason());
        return jobs();
    }

    /** The reach is limited, because the runs of all jobs are put in order for each page. */
    @GetMapping("/runs")
    ListPage<JobRun> runs(@RequestParam(required = false) AdminJob job, @RequestParam(required = false) Status status,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        RunPage runs = jobs.runs(job, status, page, size);
        return new ListPage<>(runs.runs(), new PageInfo(page, size, runs.total()));
    }

    @GetMapping("/rejected-data")
    ListPage<RejectedData.Entry> rejectedData(@RequestParam RejectedData.Kind kind,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        RejectedData.Page found = rejected.list(kind, page, size);
        return new ListPage<>(found.entries(), new PageInfo(page, size, found.total()));
    }

    @PostMapping("/portfolio-files/{fileId}/runs")
    Answer readPortfolioAgain(@AuthenticationPrincipal Actor actor, @PathVariable long fileId) {
        return operations.readPortfolioAgain(actor, fileId);
    }

    @GetMapping("/audit-log")
    ListPage<AuditEntry> auditLog(@RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        return new ListPage<>(audit.list(page, size), new PageInfo(page, size, audit.count()));
    }

    record JobList(List<JobState> data) {
    }

    record ListPage<T>(List<T> data, PageInfo page) {
    }

    /** @param reason needed for a pause */
    record Schedule(@NotNull Boolean paused, @Size(max = 200) String reason) {

        /** Null to resume. */
        String pauseReason() {
            if (!paused) {
                return null;
            }
            if (reason == null || reason.isBlank()) {
                throw new InvalidInputException("reason", "is needed for a pause");
            }
            return reason.strip();
        }
    }
}
