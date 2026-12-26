package com.fundpulse.admin.web;

import com.fundpulse.ingestion.api.OfficialNavJob;
import com.fundpulse.ingestion.api.OfficialNavJob.Run;
import com.fundpulse.ingestion.api.Trigger;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lets an operator start NAV ingestion without waiting for the schedule. Not part of the public API description. */
@Hidden
@RestController
class OfficialNavRunController {

    private final OfficialNavJob job;

    OfficialNavRunController(OfficialNavJob job) {
        this.job = job;
    }

    /** Answers when the run has ended. The result says whether it worked. */
    @PostMapping("/api/v1/admin/official-nav-runs")
    ResponseEntity<Run> run() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(job.run(Trigger.OPERATOR));
    }
}
