package com.fundpulse.inav.web;

import com.fundpulse.inav.domain.Contributions;
import com.fundpulse.inav.domain.Contributions.Others;
import com.fundpulse.inav.domain.EquityMethod;
import com.fundpulse.inav.domain.Estimate;
import com.fundpulse.inav.domain.Estimate.EstimatedHolding;
import com.fundpulse.inav.domain.Estimate.WeightBasis;
import com.fundpulse.inav.domain.HoldingProblem;
import com.fundpulse.inav.domain.IndicativeNavService;
import com.fundpulse.inav.domain.IndicativeNavService.BaseUnavailable;
import com.fundpulse.inav.domain.IndicativeNavService.Day;
import com.fundpulse.inav.domain.IndicativeNavService.Detail;
import com.fundpulse.inav.domain.IndicativeNavService.IndicativeNav;
import com.fundpulse.inav.domain.IndicativeNavService.NoContributions;
import com.fundpulse.inav.domain.IndicativeNavService.PlanContributions;
import com.fundpulse.inav.domain.IndicativeNavService.PlanEstimate;
import com.fundpulse.inav.domain.IndustryContributions;
import com.fundpulse.inav.domain.StoredEstimate;
import com.fundpulse.marketdata.api.FreshnessStatus;
import com.fundpulse.shared.api.ApiResponse;
import com.fundpulse.shared.api.ApiResponse.Meta;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.SourceCredits;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
@RequestMapping("/api/v1/funds")
@Tag(name = "Indicative NAV", description = "Estimated movement of domestic equity funds since the previous close. "
        + "Indicative NAV is an estimate, not the official NAV published by the AMC. It is not a transaction price or "
        + "a guarantee of the NAV applicable to any purchase or redemption.")
class IndicativeNavController {

    private static final String DISCLAIMER = "INAV_STANDARD";
    /** The same, and that nobody has checked the accuracy yet. Only on one's own computer. */
    private static final String UNVERIFIED = "INAV_UNVERIFIED";
    private static final String CODE = "[A-Z0-9-]{1,20}";
    private static final String CODE_MESSAGE = "must be a scheme code";

    private final IndicativeNavService service;

    IndicativeNavController(IndicativeNavService service) {
        this.service = service;
    }

    @GetMapping("/{schemeCode}/indicative-nav")
    @Operation(summary = "Latest estimate of one plan, with the shares behind it",
            description = "status says whether there is an estimate, and reason why not. Percentages have 4 decimals, "
                    + "and times are UTC. A share without a usable price is listed with its problem, never as unchanged.")
    ResponseEntity<ApiResponse<DetailView>> latest(
            @PathVariable @Pattern(regexp = CODE, message = CODE_MESSAGE) String schemeCode) {
        Detail detail = service.detail(schemeCode);
        return cached(ApiResponse.of(new DetailView(EstimateView.from(detail.plan()),
                detail.holdings().stream().map(HoldingView::from).toList()), meta(detail.plan().sources())));
    }

    @GetMapping("/indicative-nav")
    @Operation(summary = "Latest estimates of several plans, in the order of the request")
    ResponseEntity<ApiResponse<List<EstimateView>>> latestOfSeveral(
            @RequestParam @Size(min = 1, max = 100)
            List<@Pattern(regexp = CODE, message = CODE_MESSAGE) String> schemeCodes) {
        List<PlanEstimate> plans = service.latest(schemeCodes);
        return cached(ApiResponse.of(plans.stream().map(EstimateView::from).toList(),
                meta(plans.stream().flatMap(plan -> plan.sources().stream()).distinct().toList())));
    }

    @GetMapping("/{schemeCode}/indicative-nav/history")
    @Operation(summary = "The estimates of one trading day, oldest first",
            description = "Without a date, the latest day that has any. The movement is the same for all plans of a fund. "
                    + "Times without an estimate are left out or withheld, never filled in.")
    ResponseEntity<ApiResponse<DayView>> history(
            @PathVariable @Pattern(regexp = CODE, message = CODE_MESSAGE) String schemeCode,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate date) {
        Day day = service.day(schemeCode, date);
        return cached(ApiResponse.of(new DayView(schemeCode, EquityMethod.VERSION, day.day(),
                day.unavailable() == null ? null : day.unavailable().name(),
                day.estimates().stream().map(PointView::from).toList()), meta(day.sources())));
    }

    @GetMapping("/{schemeCode}/indicative-nav/contributions")
    @Operation(summary = "How much each share contributed to the latest estimate of one plan",
            description = "Estimates from the last disclosed portfolio and the available prices. They do not show what "
                    + "the fund manager holds, buys or sells now. Contributions are percentage points of the fund with "
                    + "8 decimals, unrounded, so that they add up to the estimated movement. Shares without a usable "
                    + "price are in missing, and what is assumed for them is a separate part.")
    ResponseEntity<ApiResponse<ContributionsView>> contributions(
            @PathVariable @Pattern(regexp = CODE, message = CODE_MESSAGE) String schemeCode,
            @Parameter(description = "Length of topPositive and topNegative")
            @RequestParam(defaultValue = "5") @Min(1) @Max(25) int top) {
        PlanContributions result = service.contributions(schemeCode);
        return cached(ApiResponse.of(ContributionsView.from(result, top), meta(result.plan().sources())));
    }

    private Meta meta(List<DataProvider> sources) {
        Meta meta = SourceCredits.meta(sources);
        return new Meta(meta.demo(), meta.sources(), service.isUnverified() ? UNVERIFIED : DISCLAIMER);
    }

    /** Short, because estimates change every few minutes and must disappear quickly when they are withdrawn. */
    private static <T> ResponseEntity<T> cached(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofSeconds(30)).cachePublic()).body(body);
    }

    private static String text(BigDecimal value) {
        return value == null ? null : value.toPlainString();
    }

    private static String percent(BigDecimal fraction) {
        return percent(fraction, RoundingMode.HALF_EVEN);
    }

    private static String percent(BigDecimal fraction, RoundingMode rounding) {
        return fraction == null ? null : fraction.movePointRight(2).setScale(4, rounding).toPlainString();
    }

    /** All the decimals that are stored. */
    private static String exactPercent(BigDecimal fraction) {
        return fraction == null ? null : fraction.movePointRight(2).setScale(8, RoundingMode.HALF_EVEN).toPlainString();
    }

    enum Status {
        COMPLETE, PARTIAL, WITHHELD, UNAVAILABLE
    }

    record DetailView(EstimateView estimate, List<HoldingView> holdings) {
    }

    /**
     * @param reason            why the estimate is withheld or unavailable, or null
     * @param basis             null when unavailable
     * @param estimatedMovement null when withheld or unavailable
     * @param officialNav       the base that indicativeNav starts from, exactly as published
     * @param indicativeNavUnavailableReason why there is only a percentage
     */
    record EstimateView(String schemeCode, String methodologyVersion, Status status, String reason, BasisView basis,
            MovementView estimatedMovement, OfficialNavView officialNav, IndicativeNavView indicativeNav,
            BaseUnavailable indicativeNavUnavailableReason) {

        static EstimateView from(PlanEstimate plan) {
            if (plan.unavailable() != null) {
                return new EstimateView(plan.schemeCode(), EquityMethod.VERSION, Status.UNAVAILABLE,
                        plan.unavailable().name(), null, null, null, null, null);
            }
            Estimate estimate = plan.stored().estimate();
            IndicativeNav nav = plan.value().indicativeNav();
            return new EstimateView(plan.schemeCode(), plan.stored().method(),
                    Status.valueOf(estimate.status().name()),
                    estimate.reason() == null ? null : estimate.reason().name(),
                    BasisView.from(plan), MovementView.from(estimate),
                    nav == null ? null : new OfficialNavView(nav.base().published(), nav.base().date()),
                    nav == null ? null : new IndicativeNavView("INR", text(nav.value()), text(nav.change())),
                    plan.value().unavailable());
        }
    }

    /**
     * What the estimate is based on, and how good that is.
     *
     * @param valuationAt     the newest price time of the source when the estimate was made
     * @param oldestPriceAt   of the prices that were used, or null when none was
     * @param sessionEnded    whether this is the last estimate of its session
     * @param portfolioDate   the day the holdings are from, or null without a portfolio
     * @param coveragePercent share of the equity with a usable price, rounded down. Null when it was not looked at
     * @param cashPercent     assumed not to move, like otherPercent
     */
    record BasisView(LocalDate tradeDate, Instant valuationAt, Instant calculatedAt, FreshnessStatus freshness,
            boolean sessionEnded, long priceDelayMinutes, Instant oldestPriceAt, Instant newestPriceAt,
            LocalDate portfolioDate, WeightBasis weightBasis, String coveragePercent, String equityPercent,
            String cashPercent, String otherPercent, int pricedHoldings, int unpricedHoldings) {

        static BasisView from(PlanEstimate plan) {
            StoredEstimate stored = plan.stored();
            Estimate estimate = stored.estimate();
            return new BasisView(stored.tradeDate(), stored.valuationTime(), stored.calculatedAt(), plan.freshness(),
                    plan.sessionEnded(), plan.sources().getFirst().declaredDelay().toMinutes(),
                    estimate.oldestPriceAt(), estimate.newestPriceAt(), stored.disclosedOn(), estimate.weightBasis(),
                    percent(estimate.coverage(), RoundingMode.DOWN), percent(estimate.equityWeight()),
                    percent(estimate.cashWeight()), percent(estimate.otherWeight()), stored.pricedHoldings(),
                    stored.unpricedHoldings());
        }
    }

    /**
     * @param changePercent      since the previous close
     * @param fromPricedPercent  the part that comes from shares with a usable price
     * @param assumedPercent     the rest, on the assumption that the other shares move like the priced ones
     */
    record MovementView(String changePercent, String fromPricedPercent, String assumedPercent) {

        static MovementView from(Estimate estimate) {
            return estimate.movement() == null ? null : new MovementView(percent(estimate.movement()),
                    percent(estimate.pricedMovement()),
                    percent(estimate.movement().subtract(estimate.pricedMovement())));
        }
    }

    record OfficialNavView(String value, LocalDate navDate) {
    }

    record IndicativeNavView(String currency, String value, String change) {
    }

    /**
     * One domestic share. Its price, time and previous close are what was found, also when a problem kept them from
     * being used.
     *
     * @param weightPercent       at the previous close, as a share of net assets
     * @param contributionPercent in percentage points of the fund. Null with a problem
     */
    record HoldingView(String name, String isin, String symbol, String weightPercent, String price, Instant priceAt,
            String previousClose, String changePercent, String contributionPercent, HoldingProblem problem) {

        static HoldingView from(EstimatedHolding holding) {
            return new HoldingView(holding.name(), holding.isin(), holding.symbol(), percent(holding.weight()),
                    text(holding.price()), holding.priceAt(), text(holding.previousClose()),
                    percent(holding.stockReturn()), percent(holding.contribution()), holding.problem());
        }
    }

    /**
     * @param unavailableReason why there are no contributions. Then totals and others are null and the lists empty,
     *                          apart from missing
     * @param others            the shares with a price that are in neither top list
     * @param contributions     every share with a usable price, from the largest rise to the largest fall
     * @param missing           every share without one, the largest weight first
     * @param industriesComplete whether at least 95% of the shares, by weight, have an industry. Otherwise industries is
     *                          empty
     * @param industries        the same contributions added up by industry, in the fund house's own words
     */
    record ContributionsView(EstimateView estimate, NoContributions unavailableReason, TotalsView totals,
            List<ContributionView> topPositive, List<ContributionView> topNegative, OthersView others,
            List<ContributionView> contributions, List<ContributionView> missing, boolean industriesComplete,
            List<IndustryContributionView> industries) {

        static ContributionsView from(PlanContributions result, int top) {
            EstimateView estimate = EstimateView.from(result.plan());
            List<ContributionView> missing = views(result.missing());
            Contributions parts = result.contributions();
            if (parts == null) {
                return new ContributionsView(estimate, result.unavailable(), null, List.of(), List.of(), null,
                        List.of(), missing, false, List.of());
            }
            Others others = parts.others(top);
            return new ContributionsView(estimate, null, TotalsView.from(parts), views(parts.topPositive(top)),
                    views(parts.topNegative(top)), new OthersView(others.holdings(), exactPercent(others.contribution())),
                    views(parts.priced()), missing, result.industries().complete(),
                    result.industries().industries().stream().map(IndustryContributionView::from).toList());
        }

        private static List<ContributionView> views(List<EstimatedHolding> holdings) {
            return holdings.stream().map(ContributionView::from).toList();
        }
    }

    /**
     * positive + negative + assumed = total, which equals the movement within the tolerance.
     *
     * @param assumedPercent       for the shares without a usable price
     * @param assumedChangePercent the average change of the priced shares, which is assumed for the others. 4 decimals
     * @param missingWeightPercent weight of the shares without a usable price. 4 decimals
     * @param differencePercent    total minus movement
     */
    record TotalsView(String positivePercent, String negativePercent, String assumedPercent, String totalPercent,
            String movementPercent, String differencePercent, String tolerancePercent, String assumedChangePercent,
            String missingWeightPercent) {

        static TotalsView from(Contributions parts) {
            return new TotalsView(exactPercent(parts.positive()), exactPercent(parts.negative()),
                    exactPercent(parts.assumed()), exactPercent(parts.total()), exactPercent(parts.movement()),
                    exactPercent(parts.difference()), exactPercent(parts.tolerance()),
                    percent(parts.averageReturn()), percent(parts.missingWeight()));
        }
    }

    record OthersView(int holdings, String contributionPercent) {
    }

    /**
     * One domestic share.
     *
     * @param disclosedWeightPercent as in the portfolio
     * @param weightPercent          the one that was used: at the previous close, as a share of all lines
     * @param contributionPercent    weightPercent times changePercent, in percentage points. Null with a problem
     */
    record ContributionView(String name, String isin, String symbol, String disclosedWeightPercent,
            String weightPercent, String price, Instant priceAt, String previousClose, String changePercent,
            String contributionPercent, HoldingProblem problem) {

        static ContributionView from(EstimatedHolding holding) {
            return new ContributionView(holding.name(), holding.isin(), holding.symbol(), percent(holding.disclosed()),
                    percent(holding.weight()), text(holding.price()), holding.priceAt(), text(holding.previousClose()),
                    percent(holding.stockReturn()), exactPercent(holding.contribution()), holding.problem());
        }
    }

    /**
     * @param name                null for shares whose industry is not given
     * @param weightPercent       at the previous close, of all its shares. 4 decimals, like pricedWeightPercent
     * @param contributionPercent percentage points of the fund. Null when none of its shares has a usable price
     * @param changePercent       average of its priced shares, or null when they are less than 85% of it by weight
     */
    record IndustryContributionView(String name, int pricedHoldings, int unpricedHoldings, String weightPercent,
            String pricedWeightPercent, String contributionPercent, String changePercent) {

        static IndustryContributionView from(IndustryContributions.Part part) {
            return new IndustryContributionView(part.name(), part.priced(), part.unpriced(), percent(part.weight()),
                    percent(part.pricedWeight()), exactPercent(part.contribution()), percent(part.averageReturn()));
        }
    }

    record DayView(String schemeCode, String methodologyVersion, LocalDate tradeDate, String unavailableReason,
            List<PointView> estimates) {
    }

    /** @param changePercent null when withheld */
    record PointView(Instant valuationAt, Estimate.Status status, String changePercent, String coveragePercent) {

        static PointView from(StoredEstimate stored) {
            Estimate estimate = stored.estimate();
            return new PointView(stored.valuationTime(), estimate.status(), percent(estimate.movement()),
                    percent(estimate.coverage(), RoundingMode.DOWN));
        }
    }
}
