package com.fundpulse.admin.web;

import com.fundpulse.admin.domain.Actor;
import com.fundpulse.admin.domain.AuditLog;
import com.fundpulse.admin.domain.AuditLog.Action;
import com.fundpulse.admin.domain.AuditLog.Outcome;
import com.fundpulse.ingestion.api.PortfolioUpload;
import com.fundpulse.ingestion.api.PortfolioUpload.Run;
import com.fundpulse.ingestion.api.PortfolioUpload.Upload;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.constraints.Pattern;
import java.io.IOException;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Lets an operator store a fund house's public portfolio file. Not part of the public API description. */
@Hidden
@RestController
class PortfolioUploadController {

    private final PortfolioUpload uploads;
    private final AuditLog audit;

    PortfolioUploadController(PortfolioUpload uploads, AuditLog audit) {
        this.uploads = uploads;
        this.audit = audit;
    }

    /** Answers when the file has been read. The result says whether it worked. */
    @PostMapping(path = "/api/v1/admin/portfolio-disclosures", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<Run> upload(@AuthenticationPrincipal Actor actor,
            @RequestParam @Pattern(regexp = "[A-Z0-9_]{1,40}", message = "must be a provider code") String provider,
            @RequestParam MultipartFile file,
            @RequestParam(required = false)
            @Pattern(regexp = "https://\\S{1,2000}", message = "must be an https address") String sourceUrl,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate publishedOn) throws IOException {
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().replace("\0", "");
        Upload upload = new Upload(provider, name, file.getBytes(), sourceUrl, publishedOn);
        Run run = audit.around(actor, Action.UPLOAD_PORTFOLIO, provider,
                Map.of("fileName", name, "bytes", upload.content().length), () -> uploads.store(upload),
                end -> new Outcome(end.result().name(), end.runId()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(run);
    }
}
