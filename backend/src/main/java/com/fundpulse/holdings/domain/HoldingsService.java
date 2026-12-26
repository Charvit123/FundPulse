package com.fundpulse.holdings.domain;

import com.fundpulse.fund.api.PlanProfile;
import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.persistence.HoldingsRepository;
import com.fundpulse.marketdata.api.SecurityLookup;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.shared.api.ResourceNotFoundException;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads disclosed portfolios. They say what a fund held on a past day, never what it holds now. */
@Service
@Transactional(readOnly = true)
public class HoldingsService {

    /** A monthly portfolio should have been replaced after this. Assumption A-1 in PRODUCT_REQUIREMENTS.md. */
    private static final int REPLACED_WITHIN_DAYS = 45;
    private static final Set<AssetClass> SHARES = EnumSet.of(AssetClass.EQUITY, AssetClass.FOREIGN_EQUITY);

    private final SchemePlans plans;
    private final HoldingsRepository repository;
    private final SecurityLookup securities;
    private final DataProviders providers;
    private final Clock clock;

    HoldingsService(SchemePlans plans, HoldingsRepository repository, SecurityLookup securities,
            DataProviders providers, Clock clock) {
        this.plans = plans;
        this.repository = repository;
        this.securities = securities;
        this.providers = providers;
        this.clock = clock;
    }

    /** @param asOf the day of the portfolio, or null for the latest one */
    public Portfolio portfolio(String schemeCode, LocalDate asOf) {
        PlanProfile plan = plan(schemeCode);
        Map<String, DataProvider> visible = visibleProviders();
        LocalDate latest = repository.latestDate(plan.schemeId(), visible.keySet()).orElse(null);
        if (asOf == null && latest == null) {
            return Portfolio.none(reason(plan, visible));
        }
        Disclosure disclosure = repository.find(plan.schemeId(), asOf == null ? latest : asOf, visible.keySet())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No portfolio of " + schemeCode + " as of " + asOf + " is available."));

        List<Holding> holdings = repository.holdings(disclosure.id());
        SecurityLookup.Matches matches = securities.byIsin(holdings.stream().map(Holding::isin)
                .filter(Objects::nonNull).collect(Collectors.toSet())).orElse(null);
        List<Line> lines = holdings.stream().map(holding -> line(holding, matches)).toList();

        LocalDate today = MarketTime.dateOf(clock.instant());
        DataProvider provider = visible.get(disclosure.providerCode());
        List<DataProvider> sources = new ArrayList<>(List.of(provider));
        if (lines.stream().anyMatch(line -> line.symbol() != null)) {
            sources.add(matches.source());
        }
        long age = ChronoUnit.DAYS.between(disclosure.asOf(), today);
        return new Portfolio(disclosure, null, latest, age,
                disclosure.asOf().equals(latest) && age > REPLACED_WITHIN_DAYS, lines,
                provider.allows(UsageRight.DERIVE, today) ? summary(holdings) : null, sources);
    }

    /** Newest first. */
    public History history(String schemeCode, int page, int size) {
        PlanProfile plan = plan(schemeCode);
        Map<String, DataProvider> visible = visibleProviders();
        List<Disclosure> found = repository.history(plan.schemeId(), visible.keySet(), size, (long) page * size);
        return new History(found, repository.count(plan.schemeId(), visible.keySet()),
                found.stream().map(Disclosure::providerCode).distinct().sorted().map(visible::get).toList());
    }

    private PlanProfile plan(String schemeCode) {
        PlanProfile plan = plans.findVisible(List.of(schemeCode)).get(schemeCode);
        if (plan == null) {
            throw new ResourceNotFoundException("No fund with the scheme code " + schemeCode + " is available.");
        }
        return plan;
    }

    private Unavailable reason(PlanProfile plan, Map<String, DataProvider> visible) {
        return repository.sourceOfAmc(plan.amcId())
                .map(source -> visible.containsKey(source) ? Unavailable.NOT_RECEIVED : Unavailable.NOT_PERMITTED)
                .orElse(Unavailable.AMC_NOT_COVERED);
    }

    private Map<String, DataProvider> visibleProviders() {
        return providers.displayable().stream().collect(Collectors.toMap(DataProvider::code, Function.identity()));
    }

    private static Line line(Holding holding, SecurityLookup.Matches matches) {
        if (holding.isin() == null && holding.statedIsin() != null) {
            return new Line(holding, StockMatch.INVALID_ISIN, null);
        }
        if (!SHARES.contains(holding.assetClass())) {
            return new Line(holding, StockMatch.NOT_APPLICABLE, null);
        }
        if (holding.isin() == null) {
            return new Line(holding, StockMatch.NO_ISIN, null);
        }
        if (matches == null) {
            return new Line(holding, StockMatch.NOT_CHECKED, null);
        }
        Set<String> symbols = matches.symbols().getOrDefault(holding.isin(), Set.of());
        return switch (symbols.size()) {
            case 0 -> new Line(holding, StockMatch.UNMATCHED, null);
            case 1 -> new Line(holding, StockMatch.MATCHED, symbols.iterator().next());
            default -> new Line(holding, StockMatch.AMBIGUOUS, null);
        };
    }

    private static Summary summary(List<Holding> holdings) {
        List<Share> classes = shares(holdings, holding ->
                holding.assetClass() == null ? null : holding.assetClass().name());
        List<Share> industries = shares(holdings.stream()
                .filter(holding -> SHARES.contains(holding.assetClass())).toList(), Holding::industry);
        return new Summary(sum(holdings), classes, industries);
    }

    /** Groups that differ only in letter case or spaces are one group. Lines without a group are kept as null. */
    private static List<Share> shares(List<Holding> holdings, Function<Holding, String> group) {
        Map<String, List<Holding>> groups = new LinkedHashMap<>();
        holdings.forEach(holding -> groups.computeIfAbsent(comparable(group.apply(holding)), key -> new ArrayList<>())
                .add(holding));
        return groups.values().stream()
                .map(lines -> new Share(group.apply(lines.getFirst()), sum(lines), lines.size()))
                .sorted(Comparator.comparing(Share::weight).reversed()
                        .thenComparing(Share::name, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private static String comparable(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").strip();
    }

    private static BigDecimal sum(Collection<Holding> holdings) {
        return holdings.stream().map(Holding::weight).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public enum Unavailable {
        /** FundPulse has no source for this fund house. */
        AMC_NOT_COVERED,
        /** There is a source, but its data may not be shown. */
        NOT_PERMITTED,
        /** The fund house is covered, but no portfolio of this fund was stored. */
        NOT_RECEIVED
    }

    /**
     * @param disclosure null when unavailable says why there is none
     * @param latest     the day of the latest portfolio
     * @param ageDays    days since the portfolio was held
     * @param overdue    whether a newer portfolio should have arrived. Always false for an earlier portfolio
     * @param summary    null when the source does not allow calculations
     */
    public record Portfolio(Disclosure disclosure, Unavailable unavailable, LocalDate latest, long ageDays,
            boolean overdue, List<Line> lines, Summary summary, List<DataProvider> sources) {

        static Portfolio none(Unavailable reason) {
            return new Portfolio(null, reason, null, 0, false, List.of(), null, List.of());
        }
    }

    /** @param symbol only when match is MATCHED */
    public record Line(Holding holding, StockMatch match, String symbol) {
    }

    /**
     * Sums of the known weights.
     *
     * @param industries of shares only, in the fund house's words
     */
    public record Summary(BigDecimal total, List<Share> assetClasses, List<Share> industries) {
    }

    /** @param name null for lines without a known group */
    public record Share(String name, BigDecimal weight, int holdings) {
    }

    public record History(List<Disclosure> disclosures, long total, List<DataProvider> sources) {
    }
}
