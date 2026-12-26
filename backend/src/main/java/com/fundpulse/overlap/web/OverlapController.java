package com.fundpulse.overlap.web;

import com.fundpulse.fund.api.FundCatalog.PlanDescription;
import com.fundpulse.fund.api.OptionType;
import com.fundpulse.fund.api.PlanType;
import com.fundpulse.holdings.api.DisclosedPortfolios.Missing;
import com.fundpulse.holdings.api.PortfolioFigures;
import com.fundpulse.marketdata.api.SecurityEvent;
import com.fundpulse.overlap.api.PairOverlap;
import com.fundpulse.overlap.api.PortfolioOverlaps.OverlapUnavailable;
import com.fundpulse.overlap.api.PortfolioOverlaps.Pair;
import com.fundpulse.overlap.domain.OverlapService;
import com.fundpulse.overlap.domain.OverlapService.Held;
import com.fundpulse.overlap.domain.OverlapService.OverlapFund;
import com.fundpulse.overlap.domain.OverlapService.Overlaps;
import com.fundpulse.overlap.domain.OverlapService.SharedStock;
import com.fundpulse.overlap.domain.OverlapWarning;
import com.fundpulse.shared.api.ApiResponse;
import com.fundpulse.sourcing.api.SourceCredits;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/funds/overlap")
@Tag(name = "Stock overlap",
        description = "What the disclosed portfolios of public funds have in common. "
                + "Not about anybody's own investments.")
class OverlapController {

    private final OverlapService service;

    OverlapController(OverlapService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Shares and industries that two to five plans have in common",
            description = "From the latest disclosed portfolio of each fund, whose dates can differ. A pair without a "
                    + "percentage says why. Unknown codes are listed, and the other funds are still compared. 404 when "
                    + "no code is known.")
    ResponseEntity<ApiResponse<OverlapsView>> overlaps(
            @RequestParam @Size(min = 2, max = 5, message = "must have 2 to 5 scheme codes")
            List<@Pattern(regexp = "[A-Z0-9-]{1,20}", message = "must be a scheme code") String> schemeCodes) {
        Overlaps overlaps = service.overlaps(schemeCodes);
        // One minute, so that data disappears quickly when a source's rights end.
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic())
                .body(ApiResponse.of(OverlapsView.from(overlaps), SourceCredits.meta(overlaps.sources())));
    }

    private static String percent(BigDecimal fraction) {
        return fraction == null ? null
                : fraction.movePointRight(2).setScale(4, RoundingMode.HALF_EVEN).toPlainString();
    }

    /**
     * @param unknownSchemeCodes codes that do not exist or may not be shown
     * @param pairs              every pair once, in the order of the funds
     * @param sharedStocks       Indian shares in at least two of the portfolios
     */
    record OverlapsView(String methodologyVersion, Set<OverlapWarning> warnings, List<String> unknownSchemeCodes,
            List<OverlapFundView> funds, List<PairView> pairs, List<SharedStockView> sharedStocks) {

        static OverlapsView from(Overlaps overlaps) {
            return new OverlapsView(PortfolioFigures.METHODOLOGY, overlaps.warnings(), overlaps.unknownCodes(),
                    overlaps.funds().stream().map(OverlapFundView::from).toList(),
                    overlaps.pairs().stream().map(PairView::from).toList(),
                    overlaps.stocks().stream().map(SharedStockView::from).toList());
        }
    }

    /** @param ended whether a source says that the fund was closed or merged */
    record OverlapFundView(String schemeCode, String name, String amcName, String categoryName, PlanType plan,
            OptionType option, String planText, String optionText, boolean ended, OverlapPortfolioView portfolio) {

        static OverlapFundView from(OverlapFund fund) {
            PlanDescription plan = fund.plan();
            return new OverlapFundView(plan.profile().schemeCode(), plan.name(), plan.amcName(),
                    plan.category() == null ? null : plan.category().name(), plan.profile().plan(),
                    plan.profile().option(), plan.planText(), plan.optionText(), plan.ended(),
                    OverlapPortfolioView.from(fund));
        }
    }

    /**
     * Everything but the reason is null or empty when there is no portfolio.
     *
     * @param holdings              lines in the portfolio, including cash
     * @param holdingsWithoutWeight lines that no percentage includes
     * @param securities            positions apart from cash and derivatives
     * @param industries            of shares only, in the fund house's own words, largest first
     */
    record OverlapPortfolioView(LocalDate asOfDate, Long ageDays, Boolean overdue, Missing unavailableReason,
            Integer holdings, Integer holdingsWithoutWeight, Integer securities, String largestPercent,
            String topFivePercent, String topTenPercent, String equityWithoutIsinPercent,
            List<OverlapIndustryView> industries) {

        static OverlapPortfolioView from(OverlapFund fund) {
            PortfolioFigures figures = fund.figures();
            if (figures == null) {
                return new OverlapPortfolioView(
                        null, null, null, fund.missing(), null, null, null, null, null, null, null, List.of());
            }
            return new OverlapPortfolioView(fund.asOf(), fund.ageDays(), fund.overdue(), null, figures.lines(),
                    figures.linesWithoutWeight(), figures.securities(), percent(figures.largest()),
                    percent(figures.topFive()), percent(figures.topTen()), percent(figures.equityWithoutIsin()),
                    figures.industries().stream().map(industry -> new OverlapIndustryView(
                            industry.name(), percent(industry.weight()))).toList());
        }
    }

    /** @param name null for shares whose industry is not given */
    record OverlapIndustryView(String name, String weightPercent) {
    }

    /**
     * @param overlapPercent            sum of the smaller of the two weights of each common Indian share
     * @param unavailableReason         null when there is a percentage
     * @param firstInCommonPercent      weight of the common shares in the first fund
     * @param commonStocksWithoutWeight shares that both hold but that are in no percentage
     * @param commonStocks              all of them, the largest shared weight first
     * @param sectorOverlapPercent      the same sum over equal industry names, or null when a fund names none
     * @param commonSectors             the largest shared weight first
     */
    record PairView(String firstSchemeCode, String secondSchemeCode, boolean sameFund, String overlapPercent,
            OverlapUnavailable unavailableReason, String firstInCommonPercent, String secondInCommonPercent,
            int commonStocksWithoutWeight, List<PairStockView> commonStocks, String sectorOverlapPercent,
            List<PairSectorView> commonSectors) {

        static PairView from(Pair pair) {
            PairOverlap overlap = pair.overlap();
            if (overlap == null) {
                return new PairView(pair.first(), pair.second(), pair.sameFund(), null, pair.unavailable(), null, null,
                        0, List.of(), null, List.of());
            }
            return new PairView(pair.first(), pair.second(), pair.sameFund(), percent(overlap.weight()),
                    pair.unavailable(), percent(overlap.firstInCommon()), percent(overlap.secondInCommon()),
                    overlap.withoutWeight(), overlap.stocks().stream().map(stock -> new PairStockView(
                            stock.isin(), stock.name(), percent(stock.firstWeight()), percent(stock.secondWeight()),
                            percent(stock.shared()))).toList(),
                    percent(overlap.sectorWeight()), overlap.sectors().stream().map(sector -> new PairSectorView(
                            sector.name(), percent(sector.firstWeight()), percent(sector.secondWeight()),
                            percent(sector.shared()))).toList());
        }
    }

    record PairStockView(String isin, String name, String firstWeightPercent, String secondWeightPercent,
            String sharedPercent) {
    }

    record PairSectorView(String name, String firstWeightPercent, String secondWeightPercent, String sharedPercent) {
    }

    /**
     * @param heldBy   number of the funds that hold it
     * @param holdings one for each fund, in the order of the funds
     * @param events   recorded events up to the latest portfolio date, such as a new ISIN
     */
    record SharedStockView(String isin, String name, int heldBy, List<HeldView> holdings, List<EventView> events) {

        static SharedStockView from(SharedStock stock) {
            return new SharedStockView(stock.isin(), stock.name(), stock.heldBy(),
                    stock.held().stream().map(HeldView::from).toList(),
                    stock.events().stream().map(EventView::from).toList());
        }
    }

    /** @param weightPercent null when the share is not held, or when the portfolio does not give its weight */
    record HeldView(boolean held, String weightPercent) {

        static HeldView from(Held held) {
            return held == null ? new HeldView(false, null) : new HeldView(true, percent(held.weight()));
        }
    }

    record EventView(String isin, SecurityEvent.Kind kind, LocalDate effectiveOn, String successorIsin) {

        static EventView from(SecurityEvent event) {
            return new EventView(event.isin(), event.kind(), event.effectiveOn(), event.successorIsin());
        }
    }
}
