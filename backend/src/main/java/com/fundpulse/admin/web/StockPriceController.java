package com.fundpulse.admin.web;

import com.fundpulse.ingestion.api.IsinUpload;
import com.fundpulse.ingestion.api.StockPriceControl;
import com.fundpulse.ingestion.api.StockPriceControl.Health;
import com.fundpulse.ingestion.api.StockPriceControl.RunEntry;
import com.fundpulse.ingestion.api.StockPriceControl.RunList;
import com.fundpulse.ingestion.api.StockPriceJobs;
import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.PageInfo;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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

    StockPriceController(StockPriceJobs jobs, StockPriceControl control, IsinUpload isins) {
        this.jobs = jobs;
        this.control = control;
        this.isins = isins;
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
    ResponseEntity<StockPriceJobs.Run> fetchPrices(
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate tradeDate) {
        return answer(jobs.fetchPrices(tradeDate));
    }

    @PostMapping("/daily-runs")
    ResponseEntity<StockPriceJobs.Run> fetchDailyPrices(
            @RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate to) {
        return answer(jobs.fetchDailyPrices(from, to));
    }

    @PutMapping("/schedule")
    ResponseEntity<Health> schedule(@RequestBody @Valid Schedule schedule) {
        if (!schedule.paused()) {
            control.resume();
        } else if (schedule.reason() == null || schedule.reason().isBlank()) {
            throw new InvalidInputException("reason", "is needed for a pause");
        } else {
            control.pause(schedule.reason().strip());
        }
        return answer(control.health());
    }

    @PostMapping(path = "/isins", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<IsinUpload.Run> uploadIsins(
            @RequestParam @Pattern(regexp = "[A-Z0-9_]{1,40}", message = "must be a provider code") String provider,
            @RequestParam MultipartFile file) throws IOException {
        return answer(isins.store(provider, file.getBytes()));
    }

    private static <T> ResponseEntity<T> answer(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    record Schedule(@NotNull Boolean paused, @Size(max = 200) String reason) {
    }

    record RunPage(List<RunEntry> data, PageInfo page) {
    }
}
