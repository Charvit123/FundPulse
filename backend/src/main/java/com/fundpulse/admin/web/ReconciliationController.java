package com.fundpulse.admin.web;

import com.fundpulse.admin.domain.Actor;
import com.fundpulse.admin.domain.AdminJob;
import com.fundpulse.admin.domain.AuditLog;
import com.fundpulse.admin.domain.AuditLog.Action;
import com.fundpulse.admin.domain.AuditLog.Outcome;
import com.fundpulse.reconciliation.api.ReconciliationJob;
import com.fundpulse.reconciliation.api.ReconciliationJob.Run;
import io.swagger.v3.oas.annotations.Hidden;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Lets an operator compare estimates with official NAVs again. Not part of the public API description. */
@Hidden
@RestController
class ReconciliationController {

    static final String PATH = "/api/v1/admin/reconciliation-runs";

    private final ReconciliationJob job;
    private final AuditLog audit;

    ReconciliationController(ReconciliationJob job, AuditLog audit) {
        this.job = job;
        this.audit = audit;
    }

    /**
     * Answers when the run has ended.
     *
     * @param from needed after a correction of an old NAV. Without it, the last 10 trading days
     */
    @PostMapping(PATH)
    ResponseEntity<Run> run(@AuthenticationPrincipal Actor actor,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from) {
        Run run = audit.around(actor, Action.RUN_JOB, AdminJob.RECONCILIATION.name(),
                from == null ? Map.of() : Map.of("from", from), () -> job.run(from),
                end -> new Outcome(end.result().name(), end.runId()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(run);
    }
}
