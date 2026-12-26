package com.fundpulse.risk.web;

import com.fundpulse.performance.api.Unavailable;
import com.fundpulse.risk.api.FundRisk;
import com.fundpulse.risk.api.FundRisk.ComparedRisk;
import com.fundpulse.risk.api.FundRisk.Drawdown;
import com.fundpulse.risk.api.FundRisk.MetricValue;
import com.fundpulse.risk.api.FundRisk.NoMetric;
import com.fundpulse.risk.api.FundRisk.PeriodRisk;
import com.fundpulse.risk.api.FundRisk.PlanRisk;
import com.fundpulse.risk.api.RiskMetric;
import com.fundpulse.risk.api.RiskPeriod;
import com.fundpulse.risk.domain.Falls;
import com.fundpulse.risk.domain.RiskService;
import com.fundpulse.risk.domain.RiskService.FallHistory;
import com.fundpulse.risk.domain.RiskWarning;
import com.fundpulse.shared.api.ApiResponse;
import com.fundpulse.shared.api.ApiResponse.Meta;
import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.SourceCredits;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/funds")
@Tag(name = "Risk metrics", description = "How much the official NAV of a plan varied and fell in the past. Not a "
        + "rating, not a forecast, and not advice.")
class RiskController {

    private static final String DISCLAIMER = "PAST_PERFORMANCE";
    private static final String CODE = "[A-Z0-9-]{1,20}";
    private static final String CODE_MESSAGE = "must be a scheme code";

    private final RiskService service;

    RiskController(RiskService service) {
        this.service = service;
    }

    @GetMapping("/{schemeCode}/risk-metrics")
    @Operation(summary = "Risk metrics of one plan over 1, 3 and 5 years up to its latest whole week",
            description = "From weekly returns, times 52 or its square root for a year. The maximum drawdown is from "
                    + "every NAV. A metric without a value says why. Nothing is replaced by zero or by another series.")
    ResponseEntity<ApiResponse<RiskView>> risk(
            @PathVariable @Pattern(regexp = CODE, message = CODE_MESSAGE) String schemeCode) {
        ComparedRisk risk = service.compare(List.of(schemeCode), List.of(RiskPeriod.values()));
        return cached(ApiResponse.of(new RiskView(AssumptionsView.of(risk), PlanRiskView.from(risk.plans().getFirst())),
                meta(risk.sources())));
    }

    @GetMapping("/risk-metrics")
    @Operation(summary = "Risk metrics of several plans over the same weeks",
            description = "In the order of the request. warnings says why the figures are not like-for-like.")
    ResponseEntity<ApiResponse<ComparedRiskView>> riskOfSeveral(
            @RequestParam @Size(min = 1, max = 100)
            List<@Pattern(regexp = CODE, message = CODE_MESSAGE) String> schemeCodes,
            @Parameter(schema = @Schema(allowableValues = {"1Y", "3Y", "5Y"}))
            @RequestParam(defaultValue = "3Y") String period) {
        ComparedRisk risk = service.compare(schemeCodes, List.of(parse(period)));
        return cached(ApiResponse.of(new ComparedRiskView(AssumptionsView.of(risk), RiskWarning.of(risk.plans()),
                risk.plans().stream().map(PlanRiskView::from).toList()), meta(risk.sources())));
    }

    @GetMapping("/{schemeCode}/risk-metrics/drawdown")
    @Operation(summary = "How far one plan was below its highest NAV so far, on each day with a NAV",
            description = "Percent, zero or below, oldest first. A peak from before the period does not count.")
    ResponseEntity<ApiResponse<DrawdownHistoryView>> drawdown(
            @PathVariable @Pattern(regexp = CODE, message = CODE_MESSAGE) String schemeCode,
            @Parameter(schema = @Schema(allowableValues = {"1Y", "3Y", "5Y"}))
            @RequestParam(defaultValue = "3Y") String period) {
        RiskPeriod length = parse(period);
        FallHistory history = service.falls(schemeCode, length);
        return cached(ApiResponse.of(DrawdownHistoryView.from(schemeCode, length, history), meta(history.sources())));
    }

    private static RiskPeriod parse(String period) {
        return Arrays.stream(RiskPeriod.values()).filter(value -> value.code().equals(period)).findFirst()
                .orElseThrow(() -> new InvalidInputException("period", "must be one of 1Y, 3Y, 5Y"));
    }

    private static Meta meta(List<DataProvider> sources) {
        Meta meta = SourceCredits.meta(sources);
        return new Meta(meta.demo(), meta.sources(), DISCLAIMER);
    }

    /** One minute, so that data disappears quickly when a source's rights end. */
    private static <T> ResponseEntity<T> cached(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic()).body(body);
    }

    /**
     * @param periodsPerYear   what weekly figures are multiplied by, or by its square root
     * @param riskFreeRateName the series in use, or null when there is none
     */
    record AssumptionsView(String methodologyVersion, String returnFrequency, int periodsPerYear,
            String riskFreeRateName) {

        static AssumptionsView of(ComparedRisk risk) {
            return new AssumptionsView(FundRisk.METHODOLOGY, "WEEKLY", 52, risk.riskFreeName());
        }
    }

    record RiskView(AssumptionsView assumptions, PlanRiskView plan) {
    }

    record ComparedRiskView(AssumptionsView assumptions, Set<RiskWarning> warnings, List<PlanRiskView> plans) {
    }

    /**
     * @param benchmark          the stated benchmark, or null when it is unknown
     * @param benchmarkAvailable whether its total return levels may be used
     * @param unavailableReason  why the plan has no metrics at all, or null
     */
    record PlanRiskView(String schemeCode, LocalDate firstNavDate, String benchmark, boolean benchmarkAvailable,
            Unavailable unavailableReason, List<PeriodRiskView> periods) {

        static PlanRiskView from(PlanRisk plan) {
            return new PlanRiskView(plan.plan().schemeCode(), plan.firstNavDate(), plan.benchmark(),
                    plan.hasBenchmarkLevels(), plan.unavailable(),
                    plan.periods().stream().map(PeriodRiskView::from).toList());
        }
    }

    /**
     * @param startDate       Friday of the week whose last NAV the first return starts from
     * @param endDate         Friday of the last whole week
     * @param expectedReturns weekly returns in a period without gaps
     */
    record PeriodRiskView(String period, LocalDate startDate, LocalDate endDate, int expectedReturns,
            boolean includesLargeNavChange, List<MetricView> metrics, DrawdownView maximumDrawdown) {

        static PeriodRiskView from(PeriodRisk risk) {
            return new PeriodRiskView(risk.period().code(), risk.start(), risk.end(), risk.period().weeks(),
                    risk.largeChange(), risk.metrics().stream().map(MetricView::from).toList(),
                    DrawdownView.from(risk.drawdown()));
        }
    }

    /**
     * @param value        with 4 decimals, or null when unavailableReason says why
     * @param observations weekly returns that were used, or NAVs for MAXIMUM_DRAWDOWN
     */
    record MetricView(RiskMetric metric, RiskMetric.Unit unit, String value, int observations,
            NoMetric unavailableReason) {

        static MetricView from(MetricValue metric) {
            return new MetricView(metric.metric(), metric.metric().unit(),
                    metric.value() == null ? null : metric.value().toPlainString(), metric.observations(),
                    metric.unavailable());
        }
    }

    /** @param recoveredDate null when the NAV was not back at the peak by the end of the period */
    record DrawdownView(String percent, LocalDate peakDate, LocalDate lowDate, LocalDate recoveredDate) {

        static DrawdownView from(Drawdown drawdown) {
            return drawdown == null ? null : new DrawdownView(drawdown.percent().toPlainString(), drawdown.peak(),
                    drawdown.low(), drawdown.recovered());
        }
    }

    /** @param available false when the plan or the period has no figures. The metrics say why */
    record DrawdownHistoryView(String schemeCode, String methodologyVersion, String period, boolean available,
            DrawdownView maximumDrawdown, List<FallView> falls) {

        static DrawdownHistoryView from(String schemeCode, RiskPeriod period, FallHistory history) {
            Falls falls = history.falls();
            return new DrawdownHistoryView(schemeCode, FundRisk.METHODOLOGY, period.code(), falls != null,
                    falls == null ? null : DrawdownView.from(falls.largest()),
                    falls == null ? List.of() : falls.points().stream()
                            .map(point -> new FallView(point.day(), point.percent().toPlainString())).toList());
        }
    }

    record FallView(LocalDate navDate, String percent) {
    }
}
