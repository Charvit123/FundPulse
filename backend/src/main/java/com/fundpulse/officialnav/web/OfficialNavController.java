package com.fundpulse.officialnav.web;

import com.fundpulse.officialnav.domain.OfficialNav;
import com.fundpulse.officialnav.domain.OfficialNavService;
import com.fundpulse.officialnav.domain.OfficialNavService.History;
import com.fundpulse.officialnav.domain.OfficialNavService.Latest;
import com.fundpulse.officialnav.domain.OfficialNavService.Series;
import com.fundpulse.shared.api.ApiResponse;
import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.PageInfo;
import com.fundpulse.sourcing.api.SourceCredits;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/funds/{schemeCode}/nav")
@Tag(name = "Official NAV", description = "NAVs as published by the source. Never estimates.")
class OfficialNavController {

    private static final String CODE = "[A-Z0-9-]{1,20}";
    private static final String CODE_MESSAGE = "must be a scheme code";

    private final OfficialNavService service;

    OfficialNavController(OfficialNavService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "The latest official NAV of one plan",
            description = "The value is in INR per unit, exactly as published. officialNav is null when no NAV is "
                    + "available. late is true when the NAV of expectedNavDate or a later day should have arrived.")
    ResponseEntity<ApiResponse<LatestView>> latest(
            @PathVariable @Pattern(regexp = CODE, message = CODE_MESSAGE) String schemeCode) {
        Latest latest = service.latest(schemeCode);
        return cached(ApiResponse.of(LatestView.from(schemeCode, latest), SourceCredits.meta(latest.sources())));
    }

    @GetMapping("/history")
    @Operation(summary = "Official NAVs of one plan, newest first",
            description = "One entry for each day with a published NAV. Other days are left out, never filled in.")
    ResponseEntity<ApiResponse<List<NavView>>> history(
            @PathVariable @Pattern(regexp = CODE, message = CODE_MESSAGE) String schemeCode,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        checkOrder(from, to);
        History history = service.history(schemeCode, from, to, page, size);
        return cached(ApiResponse.page(history.navs().stream().map(NavView::from).toList(),
                new PageInfo(page, size, history.total()), SourceCredits.meta(history.sources())));
    }

    @GetMapping("/series")
    @Operation(summary = "Official NAVs of one plan for a chart, oldest first",
            description = "Every published NAV in the period, without pages. Other days are left out, never filled in.")
    ResponseEntity<ApiResponse<List<PointView>>> series(
            @PathVariable @Pattern(regexp = CODE, message = CODE_MESSAGE) String schemeCode,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to) {
        checkOrder(from, to);
        Series series = service.series(schemeCode, from, to);
        return cached(ApiResponse.of(
                series.navs().stream().map(nav -> new PointView(nav.navDate(), nav.value())).toList(),
                SourceCredits.meta(series.sources())));
    }

    private static void checkOrder(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new InvalidInputException("from", "must not be after to");
        }
    }

    /** One minute, so that data disappears quickly when a source's rights end. */
    private static <T> ResponseEntity<T> cached(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic()).body(body);
    }

    /** @param value exactly as published */
    record PointView(LocalDate navDate, String value) {
    }

    record LatestView(
            String schemeCode, String currency, NavView officialNav, LocalDate expectedNavDate, Boolean late) {

        static LatestView from(String schemeCode, Latest latest) {
            return new LatestView(schemeCode, "INR", latest.nav() == null ? null : NavView.from(latest.nav()),
                    latest.expectedDate(), latest.late());
        }
    }

    /**
     * @param value             exactly as published
     * @param navDate           the day the NAV applies to
     * @param corrected         whether the source changed the value after first publishing it
     * @param sourcePublishedAt when the source says it last changed its file, or null
     */
    record NavView(String value, LocalDate navDate, boolean corrected, Instant sourcePublishedAt, Instant receivedAt) {

        static NavView from(OfficialNav nav) {
            return new NavView(nav.value(), nav.navDate(), nav.revision() > 1, nav.publishedAt(), nav.receivedAt());
        }
    }
}
