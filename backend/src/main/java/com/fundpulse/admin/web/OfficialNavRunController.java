package com.fundpulse.admin.web;

import com.fundpulse.admin.domain.Actor;
import com.fundpulse.admin.domain.AdminJob;
import com.fundpulse.admin.domain.AuditLog;
import com.fundpulse.admin.domain.AuditLog.Action;
import com.fundpulse.admin.domain.AuditLog.Outcome;
import com.fundpulse.ingestion.api.OfficialNavJob;
import com.fundpulse.ingestion.api.OfficialNavJob.Run;
import com.fundpulse.ingestion.api.Trigger;
import io.swagger.v3.oas.annotations.Hidden;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lets an operator start NAV ingestion without waiting for the schedule. Not part of the public API description. */
@Hidden
@RestController
class OfficialNavRunController {

    private final OfficialNavJob job;
    private final AuditLog audit;

    OfficialNavRunController(OfficialNavJob job, AuditLog audit) {
        this.job = job;
        this.audit = audit;
    }

    /** Answers when the run has ended. The result says whether it worked. */
    @PostMapping("/api/v1/admin/official-nav-runs")
    ResponseEntity<Run> run(@AuthenticationPrincipal Actor actor) {
        Run run = audit.around(actor, Action.RUN_JOB, AdminJob.OFFICIAL_NAV.name(), Map.of(),
                () -> job.run(Trigger.OPERATOR), end -> new Outcome(end.result().name(), end.runId()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(run);
    }
}
