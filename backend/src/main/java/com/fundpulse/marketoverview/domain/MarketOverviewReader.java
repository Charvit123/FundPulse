package com.fundpulse.marketoverview.domain;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.fund.api.FundCatalog;
import com.fundpulse.fund.api.FundCatalog.PlanDescription;
import com.fundpulse.fund.api.OptionType;
import com.fundpulse.fund.api.PlanType;
import com.fundpulse.holdings.api.DisclosedPortfolios;
import com.fundpulse.holdings.api.DisclosedPortfolios.LatestPortfolio;
import com.fundpulse.inav.api.MarketEstimates;
import com.fundpulse.inav.api.MarketEstimates.MarketDay;
import com.fundpulse.marketdata.api.FreshnessStatus;
import com.fundpulse.marketdata.api.PriceFeed;
import com.fundpulse.marketdata.api.PriceFeed.FeedStatus;
import com.fundpulse.marketdata.api.ReferenceSeries;
import com.fundpulse.marketdata.api.ReferenceSeries.TotalReturnLevels;
import com.fundpulse.marketoverview.domain.MarketOverview.Categories;
import com.fundpulse.marketoverview.domain.MarketOverview.Estimates;
import com.fundpulse.marketoverview.domain.MarketOverview.Indices;
import com.fundpulse.marketoverview.domain.MarketOverview.Mover;
import com.fundpulse.marketoverview.domain.MarketOverview.NavAge;
import com.fundpulse.marketoverview.domain.MarketOverview.Notice;
import com.fundpulse.marketoverview.domain.MarketOverview.PortfolioAge;
import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.officialnav.api.OfficialNavReader;
import com.fundpulse.performance.api.FundReturns;
import com.fundpulse.performance.api.FundReturns.Compared;
import com.fundpulse.performance.api.FundReturns.PlanReturns;
import com.fundpulse.performance.api.Unavailable;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Collects the overview from the other modules. Each of them applies its own rules on what may be shown. */
@Component
class MarketOverviewReader {

    /** An index level that is older than this says nothing about the market now. */
    private static final int INDEX_DAYS = 15;

    private final FundCatalog catalog;
    private final MarketEstimates estimates;
    private final FundReturns returns;
    private final OfficialNavReader navs;
    private final DisclosedPortfolios portfolios;
    private final ReferenceSeries references;
    private final PriceFeed prices;
    private final TradingCalendar calendar;
    private final Clock clock;

    MarketOverviewReader(FundCatalog catalog, MarketEstimates estimates, FundReturns returns, OfficialNavReader navs,
            DisclosedPortfolios portfolios, ReferenceSeries references, PriceFeed prices, TradingCalendar calendar,
            Clock clock) {
        this.catalog = catalog;
        this.estimates = estimates;
        this.returns = returns;
        this.navs = navs;
        this.portfolios = portfolios;
        this.references = references;
        this.prices = prices;
        this.calendar = calendar;
        this.clock = clock;
    }

    /** One snapshot of the database, so that a job that is storing data cannot make the parts disagree. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MarketOverview read() {
        Instant now = clock.instant();
        LocalDate today = MarketTime.dateOf(now);
        List<PlanDescription> funds = catalog.onePlanPerFund();
        MarketSession session = session(now, today);
        Estimates estimated = estimates(funds);
        FeedStatus feed = prices.status();
        NavAge navAge = navAge(funds, today);
        PortfolioAge portfolioAge = portfolioAge(funds, today);
        return new MarketOverview(now, session, estimated, categories(funds), indices(funds, today), feed, navAge,
                portfolioAge, notices(estimated, feed, navAge, portfolioAge, today));
    }

    private MarketSession session(Instant now, LocalDate today) {
        TradingSession session = calendar.sessionOn(today).orElse(null);
        String holiday = session == null ? calendar.holidayOn(today).orElse(null) : null;
        return new MarketSession(today, MarketSession.stateAt(now, today, session, holiday), session, holiday,
                calendar.sessionAfter(today).orElse(null));
    }

    private Estimates estimates(List<PlanDescription> funds) {
        Set<String> supported = estimates.supportedCategories();
        Map<Long, PlanDescription> covered = funds.stream()
                .filter(fund -> fund.category() != null && supported.contains(fund.category().code()))
                .collect(Collectors.toMap(fund -> fund.profile().schemeId(), Function.identity()));
        MarketDay day = estimates.latest(covered.keySet());
        List<Mover> movers = day.funds().stream()
                .map(fund -> new Mover(covered.get(fund.schemeId()), fund))
                .sorted(Comparator.comparing((Mover mover) -> mover.estimate().movement()).reversed()
                        .thenComparing(mover -> mover.plan().name())
                        .thenComparing(mover -> mover.plan().profile().schemeCode()))
                .toList();
        return new Estimates(day, Breadth.of(day.funds()), covered.size(), movers);
    }

    private Categories categories(List<PlanDescription> funds) {
        List<PlanDescription> plans = funds.stream()
                .filter(fund -> fund.profile().plan() == PlanType.DIRECT && fund.profile().option() == OptionType.GROWTH)
                .toList();
        Compared compared = returns.compare(plans.stream().map(plan -> plan.profile().schemeCode()).toList());
        if (compared.endDate() == null) {
            boolean notPermitted = compared.plans().stream()
                    .anyMatch(plan -> plan.unavailable() == Unavailable.NOT_PERMITTED);
            return new Categories(notPermitted ? Unavailable.NOT_PERMITTED : Unavailable.NO_NAV, null, List.of(),
                    List.of());
        }
        return new Categories(null, compared.endDate(), CategoryReturns.of(plans, compared.plans().stream()
                .collect(Collectors.toMap(PlanReturns::schemeCode, Function.identity()))), compared.sources());
    }

    /** The stated benchmarks of the funds. No other index is known to FundPulse. */
    private Indices indices(List<PlanDescription> funds, LocalDate today) {
        Map<Long, String> names = funds.stream().filter(fund -> fund.benchmarkId() != null)
                .collect(Collectors.toMap(PlanDescription::benchmarkId, PlanDescription::benchmark,
                        (one, same) -> one, TreeMap::new));
        Map<Long, TotalReturnLevels> levels =
                references.totalReturnLevels(names.keySet(), today.minusDays(INDEX_DAYS), today);
        return new Indices(
                levels.entrySet().stream().map(entry -> IndexLevel.of(names.get(entry.getKey()), entry.getValue()))
                        .sorted(Comparator.comparing(IndexLevel::name)).toList(),
                levels.values().stream().flatMap(level -> level.sources().stream()).distinct()
                        .sorted(Comparator.comparing(DataProvider::code)).toList());
    }

    private NavAge navAge(List<PlanDescription> funds, LocalDate today) {
        LocalDate expected = navs.expectedDate();
        List<LocalDate> latest = navs.onOrBefore(funds.stream().map(fund -> fund.profile().id()).toList(),
                List.of(today)).values().stream().map(byDay -> byDay.get(today)).map(NavPoint::date).toList();
        int late = expected == null ? 0 : (int) latest.stream().filter(day -> day.isBefore(expected)).count();
        return new NavAge(latest.stream().max(Comparator.naturalOrder()).orElse(null), expected,
                expected == null ? 0 : latest.size() - late, late, funds.size() - latest.size());
    }

    private PortfolioAge portfolioAge(List<PlanDescription> funds, LocalDate today) {
        List<LocalDate> days = portfolios.latestDaysBefore(funds.stream().map(fund -> fund.profile().schemeId())
                .toList(), today.plusDays(1)).values().stream().map(LatestPortfolio::asOf).sorted().toList();
        LocalDate replacedBy = today.minusDays(DisclosedPortfolios.REPLACED_WITHIN_DAYS);
        return new PortfolioAge(days.isEmpty() ? null : days.getLast(), days.isEmpty() ? null : days.getFirst(),
                days.size(), (int) days.stream().filter(day -> day.isBefore(replacedBy)).count(),
                funds.size() - days.size());
    }

    private List<Notice> notices(Estimates estimated, FeedStatus feed, NavAge navAge, PortfolioAge portfolioAge,
            LocalDate today) {
        List<Notice> notices = new ArrayList<>();
        MarketDay day = estimated.day();
        if (feed.status() == FreshnessStatus.UNAVAILABLE) {
            notices.add(new Notice(Notice.Kind.PRICES_UNAVAILABLE, null));
        }
        if (feed.status() == FreshnessStatus.STALE) {
            notices.add(new Notice(Notice.Kind.PRICES_STALE, null));
        }
        if (day.basis() != null && day.basis().freshness() == FreshnessStatus.STALE) {
            notices.add(new Notice(Notice.Kind.ESTIMATES_STALE, null));
        }
        if (day.unavailable() == MarketEstimates.Unavailable.NOT_RELEASED) {
            notices.add(new Notice(Notice.Kind.ESTIMATES_NOT_RELEASED, null));
        }
        addIfAny(notices, Notice.Kind.FUNDS_WITHOUT_ESTIMATE,
                day.missing().values().stream().mapToInt(Integer::intValue).sum());
        addIfAny(notices, Notice.Kind.NAVS_LATE, navAge.late());
        addIfAny(notices, Notice.Kind.PORTFOLIOS_OVERDUE, portfolioAge.overdue());
        if (today.isAfter(calendar.holidaysKnownUntil())) {
            notices.add(new Notice(Notice.Kind.HOLIDAYS_UNKNOWN, null));
        }
        return notices;
    }

    private static void addIfAny(List<Notice> notices, Notice.Kind kind, int funds) {
        if (funds > 0) {
            notices.add(new Notice(kind, funds));
        }
    }
}
