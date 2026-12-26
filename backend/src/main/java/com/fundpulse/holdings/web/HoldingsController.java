package com.fundpulse.holdings.web;

import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.domain.Disclosure;
import com.fundpulse.holdings.domain.Holding;
import com.fundpulse.holdings.domain.HoldingsService;
import com.fundpulse.holdings.domain.HoldingsService.History;
import com.fundpulse.holdings.domain.HoldingsService.Line;
import com.fundpulse.holdings.domain.HoldingsService.Portfolio;
import com.fundpulse.holdings.domain.HoldingsService.Share;
import com.fundpulse.holdings.domain.HoldingsService.Summary;
import com.fundpulse.holdings.domain.HoldingsService.Unavailable;
import com.fundpulse.holdings.domain.StockMatch;
import com.fundpulse.shared.api.ApiResponse;
import com.fundpulse.shared.api.PageInfo;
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
@RequestMapping("/api/v1/funds/{schemeCode}/holdings")
@Tag(name = "Disclosed holdings",
        description = "Portfolios that fund houses published for a past day. They are not live positions.")
class HoldingsController {

    private static final String CODE = "[A-Z0-9-]{1,20}";
    private static final String CODE_MESSAGE = "must be a scheme code";

    private final HoldingsService service;

    HoldingsController(HoldingsService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "The latest disclosed portfolio of a fund, or the one of an earlier day",
            description = "All lines, largest weight first. disclosure is null when no portfolio is available, and "
                    + "unavailableReason says why. Only selected fund houses are covered.")
    ResponseEntity<ApiResponse<PortfolioView>> portfolio(
            @PathVariable @Pattern(regexp = CODE, message = CODE_MESSAGE) String schemeCode,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate asOf) {
        Portfolio portfolio = service.portfolio(schemeCode, asOf);
        return cached(ApiResponse.of(
                PortfolioView.from(schemeCode, portfolio), SourceCredits.meta(portfolio.sources())));
    }

    @GetMapping("/history")
    @Operation(summary = "The days for which a disclosed portfolio of a fund is available, newest first")
    ResponseEntity<ApiResponse<List<DisclosureView>>> history(
            @PathVariable @Pattern(regexp = CODE, message = CODE_MESSAGE) String schemeCode,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        History history = service.history(schemeCode, page, size);
        return cached(ApiResponse.page(history.disclosures().stream().map(DisclosureView::from).toList(),
                new PageInfo(page, size, history.total()), SourceCredits.meta(history.sources())));
    }

    /** One minute, so that data disappears quickly when a source's rights end. */
    private static <T> ResponseEntity<T> cached(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic()).body(body);
    }

    private static String percent(BigDecimal fraction) {
        return fraction == null ? null
                : fraction.movePointRight(2).setScale(4, RoundingMode.HALF_EVEN).toPlainString();
    }

    private static String plain(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }

    /**
     * @param latestAsOfDate the day of the latest portfolio, which can be later than the one shown
     * @param ageDays        days since the portfolio was held, or null without one
     * @param overdue        whether a newer portfolio should have arrived by now
     * @param summary        null when the source does not allow calculations
     */
    record PortfolioView(String schemeCode, String currency, DisclosureView disclosure, Unavailable unavailableReason,
            LocalDate latestAsOfDate, Long ageDays, boolean overdue, SummaryView summary, List<HoldingView> holdings) {

        static PortfolioView from(String schemeCode, Portfolio portfolio) {
            Disclosure disclosure = portfolio.disclosure();
            return new PortfolioView(schemeCode, "INR", disclosure == null ? null : DisclosureView.from(disclosure),
                    portfolio.unavailable(), portfolio.latest(), disclosure == null ? null : portfolio.ageDays(),
                    portfolio.overdue(), SummaryView.from(portfolio.summary()),
                    portfolio.lines().stream().map(HoldingView::from).toList());
        }
    }

    /**
     * @param asOfDate           the day the portfolio was held
     * @param publishedOn        when the fund house published it, or null when unknown
     * @param receivedAt         when FundPulse received it
     * @param revised            whether the stored figures of this day changed later
     * @param statedTotalPercent the total in the source, or null when it gives none
     */
    record DisclosureView(LocalDate asOfDate, LocalDate publishedOn, Instant receivedAt, String sourceUrl,
            boolean revised, int holdingCount, String statedTotalPercent) {

        static DisclosureView from(Disclosure disclosure) {
            return new DisclosureView(disclosure.asOf(), disclosure.publishedOn(), disclosure.receivedAt(),
                    disclosure.sourceUrl(), disclosure.revision() > 1, disclosure.holdingCount(),
                    percent(disclosure.statedTotal()));
        }
    }

    /** Sums of the known weights. They are not adjusted to 100%. */
    record SummaryView(String totalPercent, List<ShareView> assetClasses, List<ShareView> industries) {

        static SummaryView from(Summary summary) {
            return summary == null ? null : new SummaryView(percent(summary.total()),
                    summary.assetClasses().stream().map(ShareView::from).toList(),
                    summary.industries().stream().map(ShareView::from).toList());
        }
    }

    /** @param name null for lines whose asset class or industry is not known */
    record ShareView(String name, String weightPercent, int holdings) {

        static ShareView from(Share share) {
            return new ShareView(share.name(), percent(share.weight()), share.holdings());
        }
    }

    /**
     * @param isin        null when it is missing or not valid. statedIsin has the source's text
     * @param industry    in the fund house's words
     * @param marketValue in rupees
     * @param weightText  as displayed in the source, for example a sign for a very small weight
     * @param symbol      of the matching stock in the price source
     */
    record HoldingView(String name, String isin, String statedIsin, AssetClass assetClass, String section,
            String industry, String rating, String quantity, String marketValue, String weightPercent,
            String weightText, StockMatch stockMatch, String symbol) {

        static HoldingView from(Line line) {
            Holding holding = line.holding();
            return new HoldingView(holding.name(), holding.isin(), holding.statedIsin(), holding.assetClass(),
                    holding.section(), holding.industry(), holding.rating(), plain(holding.quantity()),
                    plain(holding.marketValue()), percent(holding.weight()), holding.weightText(), line.match(),
                    line.symbol());
        }
    }
}
