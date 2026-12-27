package com.fundpulse.marketoverview.web;

import com.fundpulse.inav.api.MarketEstimates;
import com.fundpulse.inav.api.MarketEstimates.Basis;
import com.fundpulse.inav.api.MarketEstimates.MarketDay;
import com.fundpulse.inav.api.MarketEstimates.MedianPoint;
import com.fundpulse.inav.api.MarketEstimates.SectorDay;
import com.fundpulse.inav.api.MarketEstimates.SectorMovement;
import com.fundpulse.marketdata.api.FreshnessStatus;
import com.fundpulse.marketdata.api.PriceFeed.FeedStatus;
import com.fundpulse.marketoverview.domain.Breadth.Direction;
import com.fundpulse.marketoverview.domain.CategoryReturns;
import com.fundpulse.marketoverview.domain.CategoryReturns.PeriodMedian;
import com.fundpulse.marketoverview.domain.IndexLevel;
import com.fundpulse.marketoverview.domain.MarketOverview;
import com.fundpulse.marketoverview.domain.MarketOverview.Categories;
import com.fundpulse.marketoverview.domain.MarketOverview.Estimates;
import com.fundpulse.marketoverview.domain.MarketOverview.Indices;
import com.fundpulse.marketoverview.domain.MarketOverview.NavAge;
import com.fundpulse.marketoverview.domain.MarketOverview.Notice;
import com.fundpulse.marketoverview.domain.MarketOverview.PortfolioAge;
import com.fundpulse.marketoverview.domain.MarketOverviewService;
import com.fundpulse.marketoverview.domain.MarketOverviewService.Current;
import com.fundpulse.marketoverview.domain.MarketOverviewService.MoverCourse;
import com.fundpulse.marketoverview.domain.MarketOverviewService.Movers;
import com.fundpulse.marketoverview.domain.MarketSession;
import com.fundpulse.performance.api.FundReturns;
import com.fundpulse.performance.api.Unavailable;
import com.fundpulse.shared.api.ApiResponse;
import com.fundpulse.shared.api.ApiResponse.Meta;
import com.fundpulse.shared.api.Median;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.SourceCredits;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/market")
@Tag(name = "Market overview", description = "The whole market in one answer. estimates holds model estimates from "
        + "delayed prices, which are never official NAVs. categories holds past returns from official NAVs.")
class MarketOverviewController {

    private static final String ESTIMATE_DISCLAIMER = "INAV_STANDARD";
    private static final String UNVERIFIED_ESTIMATE = "INAV_UNVERIFIED";
    private static final String RETURN_DISCLAIMER = "PAST_PERFORMANCE";

    private final MarketOverviewService service;

    MarketOverviewController(MarketOverviewService service) {
        this.service = service;
    }

    @GetMapping("/overview")
    @Operation(summary = "Session, estimated movements, category returns, indices and the age of all data",
            description = "Each part says why it has no data. Percentages have 4 decimals, and times are UTC. "
                    + "Lists are sorted by the figure they show. They are not recommendations.")
    ResponseEntity<ApiResponse<OverviewView>> overview() {
        Current current = service.current();
        MarketOverview overview = current.overview();
        List<DataProvider> sources = Stream.of(overview.estimates().day().sources().stream(),
                        overview.categories().sources().stream(), overview.indices().sources().stream(),
                        Stream.of(overview.prices()).map(FeedStatus::provider).filter(Objects::nonNull)
                                .filter(provider -> overview.prices().status() != FreshnessStatus.UNAVAILABLE))
                .flatMap(part -> part).distinct().sorted(Comparator.comparing(DataProvider::code)).toList();
        return cached(ApiResponse.of(OverviewView.from(overview, current.movers()), meta(sources)));
    }

    @GetMapping("/movers")
    @Operation(summary = "Funds with the largest estimated rises and falls, for all categories or one",
            description = "Only funds whose estimate meets the coverage rule. A fund at 0.00% is in neither list.")
    ResponseEntity<ApiResponse<MoversView>> movers(
            @RequestParam(required = false)
            @Pattern(regexp = "[a-z0-9]+(-[a-z0-9]+)*", message = "must be a category code") String category,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
        MarketOverview overview = service.current().overview();
        MarketDay day = overview.estimates().day();
        return cached(ApiResponse.of(MoversView.from(category, day, service.movers(overview, category, limit)),
                meta(day.sources())));
    }

    private Meta meta(List<DataProvider> sources) {
        Meta meta = SourceCredits.meta(sources);
        return new Meta(meta.demo(), meta.sources(),
                service.areEstimatesUnverified() ? UNVERIFIED_ESTIMATE : ESTIMATE_DISCLAIMER);
    }

    /** As for single estimates, because they must disappear quickly when they are withdrawn. */
    private static <T> ResponseEntity<T> cached(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofSeconds(30)).cachePublic()).body(body);
    }

    private static boolean isDemo(List<DataProvider> sources) {
        return sources.stream().anyMatch(DataProvider::synthetic);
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

    record OverviewView(Instant createdAt, SessionView session, List<Notice> notices, EstimatesView estimates,
            CategoriesView categories, IndicesView indices, FreshnessView freshness) {

        static OverviewView from(MarketOverview overview, Movers movers) {
            return new OverviewView(overview.createdAt(), SessionView.from(overview.session()), overview.notices(),
                    EstimatesView.from(overview.estimates(), movers), CategoriesView.from(overview.categories()),
                    IndicesView.from(overview.indices()), new FreshnessView(PricesView.from(overview.prices()),
                            overview.navs(), overview.portfolios()));
        }
    }

    /**
     * @param opensAt  null, like the other two times, when the market does not open on the date
     * @param closesAt end of continuous trading
     * @param endsAt   end of the closing auction
     */
    record SessionView(LocalDate date, MarketSession.State state, Instant opensAt, Instant closesAt, Instant endsAt,
            String holiday, NextSessionView next) {

        static SessionView from(MarketSession session) {
            var today = session.session();
            return new SessionView(session.today(), session.state(), today == null ? null : today.opensAt(),
                    today == null ? null : today.closesAt(), today == null ? null : today.endsAt(), session.holiday(),
                    session.next() == null ? null
                            : new NextSessionView(session.next().date(), session.next().opensAt()));
        }
    }

    record NextSessionView(LocalDate date, Instant opensAt) {
    }

    /**
     * Never official NAVs.
     *
     * @param unavailableReason   why there are none at all. Then basis and direction are null and the lists empty
     * @param medianChangePercent null when every estimate is withheld
     * @param withoutEstimate     numbers of funds by reason
     */
    record EstimatesView(boolean demo, String methodologyVersion, MarketEstimates.Unavailable unavailableReason,
            BasisView basis, FundCountsView funds, List<MissingView> withoutEstimate, Direction direction,
            String medianChangePercent, List<MedianView> day, List<MoverView> rises, List<MoverView> falls,
            SectorsView sectors) {

        static EstimatesView from(Estimates estimates, Movers movers) {
            MarketDay day = estimates.day();
            var breadth = estimates.breadth();
            int estimated = day.funds().size();
            return new EstimatesView(isDemo(day.sources()), day.method(), day.unavailable(), BasisView.from(day),
                    new FundCountsView(estimates.totalFunds(), breadth.up(), breadth.down(), breadth.unchanged(),
                            estimates.totalFunds() - estimated),
                    day.missing().entrySet().stream().map(entry -> new MissingView(entry.getKey(), entry.getValue()))
                            .toList(),
                    breadth.direction(), percent(day.median()), day.medians().stream().map(MedianView::from).toList(),
                    movers.rises().stream().map(MoverView::from).toList(),
                    movers.falls().stream().map(MoverView::from).toList(), SectorsView.from(day.sectors()));
        }
    }

    /**
     * @param lowestCoveragePercent of the funds with an estimate, rounded down like the median
     * @param oldestPortfolioDate   of the portfolios behind the estimates
     */
    record BasisView(LocalDate tradeDate, Instant valuationAt, Instant calculatedAt, FreshnessStatus freshness,
            boolean sessionEnded, long priceDelayMinutes, String lowestCoveragePercent, String medianCoveragePercent,
            LocalDate oldestPortfolioDate, LocalDate newestPortfolioDate) {

        static BasisView from(MarketDay day) {
            Basis basis = day.basis();
            if (basis == null) {
                return null;
            }
            List<BigDecimal> coverage = day.funds().stream().map(fund -> fund.coverage()).toList();
            List<LocalDate> portfolios = day.funds().stream().map(fund -> fund.portfolioDate()).sorted().toList();
            return new BasisView(basis.tradeDate(), basis.valuationAt(), basis.calculatedAt(), basis.freshness(),
                    basis.sessionEnded(), basis.priceDelayMinutes(),
                    percent(coverage.stream().min(Comparator.naturalOrder()).orElse(null), RoundingMode.DOWN),
                    percent(Median.of(coverage), RoundingMode.DOWN),
                    portfolios.isEmpty() ? null : portfolios.getFirst(),
                    portfolios.isEmpty() ? null : portfolios.getLast());
        }
    }

    record FundCountsView(int total, int up, int down, int unchanged, int withoutEstimate) {
    }

    /** @param reason a code of the indicative NAV endpoints, for withheld or unavailable estimates */
    record MissingView(String reason, int funds) {
    }

    record MedianView(Instant valuationAt, String medianChangePercent, int funds) {

        static MedianView from(MedianPoint point) {
            return new MedianView(point.valuationAt(), percent(point.movement()), point.funds());
        }
    }

    /**
     * @param dayChangePercents the movement at each time of estimates.day, with null where the fund had no estimate
     */
    record MoverView(String schemeCode, String name, String amcName, String categoryCode, String categoryName,
            String changePercent, String coveragePercent, boolean complete, LocalDate portfolioDate,
            List<String> dayChangePercents) {

        static MoverView from(MoverCourse item) {
            var plan = item.mover().plan();
            var estimate = item.mover().estimate();
            return new MoverView(plan.profile().schemeCode(), plan.name(), plan.amcName(), plan.category().code(),
                    plan.category().name(), percent(estimate.movement()),
                    percent(estimate.coverage(), RoundingMode.DOWN), estimate.complete(), estimate.portfolioDate(),
                    item.course().stream().map(MarketOverviewController::percent).toList());
        }
    }

    /**
     * @param funds                 funds whose shares are included
     * @param fundsWithoutSectors   funds with an estimate that name a sector for too few of their shares
     */
    record SectorsView(int funds, int fundsWithoutSectors, List<SectorView> sectors) {

        static SectorsView from(SectorDay day) {
            return new SectorsView(day.funds(), day.fundsLeftOut(),
                    day.sectors().stream().map(SectorView::from).toList());
        }
    }

    /** @param changePercent null when too few of its shares have a usable price */
    record SectorView(String name, int funds, String averageWeightPercent, String changePercent) {

        static SectorView from(SectorMovement sector) {
            return new SectorView(sector.name(), sector.funds(), percent(sector.averageWeight()),
                    percent(sector.movement()));
        }
    }

    /** Past returns from official NAVs. */
    record CategoriesView(boolean demo, String methodologyVersion, String disclaimerCode,
            Unavailable unavailableReason, LocalDate endDate, List<CategoryView> categories) {

        static CategoriesView from(Categories categories) {
            return new CategoriesView(isDemo(categories.sources()), FundReturns.METHODOLOGY, RETURN_DISCLAIMER,
                    categories.unavailable(), categories.endDate(),
                    categories.categories().stream().map(CategoryView::from).toList());
        }
    }

    record CategoryView(String code, String group, String name, int funds, List<PeriodView> periods) {

        static CategoryView from(CategoryReturns item) {
            return new CategoryView(item.category().code(), item.category().group(), item.category().name(),
                    item.funds(), item.periods().stream().map(PeriodView::from).toList());
        }
    }

    /**
     * @param annualised          whether the percentage is per year
     * @param medianReturnPercent null when no fund has a return over the period
     */
    record PeriodView(String period, boolean annualised, String medianReturnPercent, int funds,
            int fundsWithLargeNavChange) {

        static PeriodView from(PeriodMedian item) {
            return new PeriodView(item.period(), item.annualised(), text(item.percent()), item.funds(),
                    item.largeChanges());
        }
    }

    /** Official closing levels of total return indices. There are no index levels from during the day. */
    record IndicesView(boolean demo, String unavailableReason, List<IndexView> indices) {

        static IndicesView from(Indices indices) {
            return new IndicesView(isDemo(indices.sources()), indices.levels().isEmpty() ? "INDEX_DATA_NOT_LICENSED"
                    : null, indices.levels().stream().map(IndexView::from).toList());
        }
    }

    record IndexView(String name, LocalDate date, String level, LocalDate previousDate, String changePercent) {

        static IndexView from(IndexLevel level) {
            return new IndexView(level.name(), level.day(), text(level.level()), level.previousDay(),
                    text(level.change()));
        }
    }

    record FreshnessView(PricesView prices, NavAge officialNavs, PortfolioAge portfolios) {
    }

    /** @param source null when no provider is configured */
    record PricesView(boolean demo, String source, Long delayMinutes, FreshnessStatus status,
            String unavailableReason, Instant pricesAsOf, Instant receivedAt) {

        static PricesView from(FeedStatus feed) {
            DataProvider provider = feed.provider();
            return new PricesView(provider != null && provider.synthetic(), provider == null ? null : provider.name(),
                    provider == null ? null : provider.declaredDelay().toMinutes(), feed.status(),
                    feed.unavailableReason(), feed.pricesAsOf(), feed.receivedAt());
        }
    }

    /** @param day times that dayChangePercents belong to */
    record MoversView(String category, String methodologyVersion, MarketEstimates.Unavailable unavailableReason,
            BasisView basis, int funds, List<Instant> day, List<MoverView> rises, List<MoverView> falls) {

        static MoversView from(String category, MarketDay day, Movers movers) {
            return new MoversView(category, day.method(), day.unavailable(), BasisView.from(day), movers.funds(),
                    day.medians().stream().map(MedianPoint::valuationAt).toList(),
                    movers.rises().stream().map(MoverView::from).toList(),
                    movers.falls().stream().map(MoverView::from).toList());
        }
    }
}
