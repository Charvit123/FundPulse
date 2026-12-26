package com.fundpulse.admin.web;

import com.fundpulse.admin.domain.Actor;
import com.fundpulse.admin.domain.AdminJob;
import com.fundpulse.admin.domain.AuditLog;
import com.fundpulse.admin.domain.AuditLog.Action;
import com.fundpulse.admin.domain.AuditLog.Outcome;
import com.fundpulse.admin.domain.JobOperations;
import com.fundpulse.ingestion.api.IsinUpload;
import com.fundpulse.ingestion.api.StockPriceControl;
import com.fundpulse.ingestion.api.StockPriceControl.Health;
import com.fundpulse.ingestion.api.StockPriceControl.RunEntry;
import com.fundpulse.ingestion.api.StockPriceControl.RunList;
import com.fundpulse.ingestion.api.StockPriceJobs;
import com.fundpulse.shared.api.PageInfo;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Lets an operator watch and control stock prices. Not part of the public API description. */
@Hidden
@RestController
@RequestMapping(StockPriceController.PATH)
class StockPriceController {

    static final String PATH = "/api/v1/admin/stock-prices";

    private final StockPriceJobs jobs;
    private final StockPriceControl control;
    private final IsinUpload isins;
    private final JobOperations operations;
    private final AuditLog audit;

    StockPriceController(StockPriceJobs jobs, StockPriceControl control, IsinUpload isins, JobOperations operations,
            AuditLog audit) {
        this.jobs = jobs;
        this.control = control;
        this.isins = isins;
        this.operations = operations;
        this.audit = audit;
    }

    @GetMapping("/health")
    ResponseEntity<Health> health() {
        return answer(control.health());
    }

    @GetMapping("/runs")
    ResponseEntity<RunPage> runs(
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        RunList list = control.runs(page, size);
        return answer(new RunPage(list.runs(), new PageInfo(page, size, list.total())));
    }

    /** Answers when the run has ended, like the other runs below. The result says whether it worked. */
    @PostMapping("/runs")
    ResponseEntity<StockPriceJobs.Run> fetchPrices(@AuthenticationPrincipal Actor actor,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate tradeDate) {
        return answer(audit.around(actor, Action.RUN_JOB, AdminJob.STOCK_PRICES.name(),
                tradeDate == null ? Map.of() : Map.of("tradeDate", tradeDate), () -> jobs.fetchPrices(tradeDate),
                StockPriceController::outcome));
    }

    @PostMapping("/daily-runs")
    ResponseEntity<StockPriceJobs.Run> fetchDailyPrices(@AuthenticationPrincipal Actor actor,
            @RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate to) {
        return answer(audit.around(actor, Action.RUN_JOB, AdminJob.DAILY_STOCK_PRICES.name(),
                Map.of("from", from, "to", to), () -> jobs.fetchDailyPrices(from, to), StockPriceController::outcome));
    }

    @PutMapping("/schedule")
    ResponseEntity<Health> schedule(@AuthenticationPrincipal Actor actor,
            @RequestBody @Valid OperationsController.Schedule schedule) {
        operations.setPause(actor, AdminJob.STOCK_PRICES, schedule.pauseReason());
        return answer(control.health());
    }

    @PostMapping(path = "/isins", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<IsinUpload.Run> uploadIsins(@AuthenticationPrincipal Actor actor,
            @RequestParam @Pattern(regexp = "[A-Z0-9_]{1,40}", message = "must be a provider code") String provider,
            @RequestParam MultipartFile file) throws IOException {
        byte[] content = file.getBytes();
        return answer(audit.around(actor, Action.UPLOAD_ISINS, provider, Map.of("bytes", content.length),
                () -> isins.store(provider, content), end -> new Outcome(end.result().name(), end.runId())));
    }

    private static Outcome outcome(StockPriceJobs.Run run) {
        return new Outcome(run.result().name(), run.runId());
    }

    private static <T> ResponseEntity<T> answer(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    record RunPage(List<RunEntry> data, PageInfo page) {
    }
}
