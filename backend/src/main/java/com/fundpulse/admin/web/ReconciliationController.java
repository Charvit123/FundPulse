package com.fundpulse.admin.web;

import com.fundpulse.reconciliation.api.ReconciliationJob;
import com.fundpulse.reconciliation.api.ReconciliationJob.Run;
import io.swagger.v3.oas.annotations.Hidden;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Lets an operator compare estimates with official NAVs again. Not part of the public API description. */
@Hidden
@RestController
class ReconciliationController {

    static final String PATH = "/api/v1/admin/reconciliation-runs";

    private final ReconciliationJob job;

    ReconciliationController(ReconciliationJob job) {
        this.job = job;
    }

    /**
     * Answers when the run has ended.
     *
     * @param from needed after a correction of an old NAV. Without it, the last 10 trading days
     */
    @PostMapping(PATH)
    ResponseEntity<Run> run(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(job.run(from));
    }
}
