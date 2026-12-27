package com.fundpulse.inav.domain;

import com.fundpulse.fund.api.PlanProfile;
import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.inav.domain.Estimate.EstimatedHolding;
import com.fundpulse.inav.domain.EstimateAccess.Gate;
import com.fundpulse.inav.persistence.EstimateRepository;
import com.fundpulse.marketdata.api.FreshnessStatus;
import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.officialnav.api.OfficialNavReader;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.shared.api.ResourceNotFoundException;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.UsageRight;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Reads stored estimates, and applies them to the official NAV of a plan. It never changes an official NAV. */
@Service
@Transactional(readOnly = true)
public class IndicativeNavService {

    private static final int NAV_DECIMALS = 4;

    private static final Logger log = LoggerFactory.getLogger(IndicativeNavService.class);

    private final SchemePlans plans;
    private final EstimateRepository estimates;
    private final OfficialNavReader navs;
    private final EstimateAccess access;
    private final Clock clock;

    IndicativeNavService(SchemePlans plans, EstimateRepository estimates, OfficialNavReader navs,
            EstimateAccess access, Clock clock) {
        this.plans = plans;
        this.estimates = estimates;
        this.navs = navs;
        this.access = access;
        this.clock = clock;
    }

    /** Whether visitors must be told that the accuracy of the estimates has not been checked. */
    public boolean isUnverified() {
        return access.isUnverified();
    }

    /** The latest estimate of one plan, with the shares behind it. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Detail detail(String schemeCode) {
        PlanEstimate plan = latest(List.of(schemeCode)).getFirst();
        return new Detail(plan, plan.unavailable() == null ? estimates.holdings(plan.stored().id()) : List.of());
    }

    /**
     * The parts of the latest estimate of one plan. One snapshot of the database is used, because a new estimate
     * deletes the shares of the one before.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PlanContributions contributions(String schemeCode) {
        Detail detail = detail(schemeCode);
        PlanEstimate plan = detail.plan();
        if (plan.unavailable() != null) {
            return new PlanContributions(plan, NoContributions.ESTIMATE_UNAVAILABLE, null,
                    IndustryContributions.NONE, List.of());
        }
        List<EstimatedHolding> missing = Contributions.missing(detail.holdings());
        if (plan.stored().estimate().movement() == null) {
            return new PlanContributions(plan, NoContributions.ESTIMATE_WITHHELD, null,
                    IndustryContributions.NONE, missing);
        }
        Contributions contributions = Contributions.of(plan.stored().estimate(), detail.holdings());
        if (!contributions.reconciles()) {
            log.error("The contributions of estimate {} differ from it by {}, and the tolerance is {}",
                    plan.stored().id(), contributions.difference(), contributions.tolerance());
            return new PlanContributions(plan, NoContributions.NOT_RECONCILED, null,
                    IndustryContributions.NONE, missing);
        }
        return new PlanContributions(plan, null, contributions, IndustryContributions.of(detail.holdings()),
                missing);
    }

    /** The latest estimate of each plan, in the order of the codes. */
    public List<PlanEstimate> latest(List<String> schemeCodes) {
        List<String> codes = schemeCodes.stream().distinct().toList();
        Map<String, PlanProfile> found = plans.findVisible(codes);
        List<PlanProfile> profiles = codes.stream().map(code -> known(code, found.get(code))).toList();
        Gate gate = access.gate();
        Map<Long, StoredEstimate> stored = estimates.latest(
                profiles.stream().map(PlanProfile::schemeId).distinct().toList(), EquityMethod.VERSION);
        Map<Long, Map<LocalDate, NavPoint>> bases = navs.onOrBefore(
                profiles.stream().map(PlanProfile::id).toList(),
                stored.values().stream().map(StoredEstimate::baseNavDate).collect(Collectors.toSet()));
        return profiles.stream().map(plan -> {
            StoredEstimate estimate = stored.get(plan.schemeId());
            Unavailable unavailable = gate.check(plan.categoryCode(), estimate);
            return unavailable != null
                    ? new PlanEstimate(plan.schemeCode(), unavailable, null, null, false, new Value(null, null),
                            List.of())
                    : estimate(plan, estimate, bases.getOrDefault(plan.id(), Map.of()), gate);
        }).toList();
    }

    /**
     * The estimates of one day, oldest first.
     *
     * @param day a trading day, or null for the latest one with estimates
     */
    public Day day(String schemeCode, LocalDate day) {
        PlanProfile plan = known(schemeCode, plans.findVisible(List.of(schemeCode)).get(schemeCode));
        Gate gate = access.gate();
        StoredEstimate latest =
                estimates.latest(List.of(plan.schemeId()), EquityMethod.VERSION).get(plan.schemeId());
        Unavailable unavailable = gate.check(plan.categoryCode(), latest);
        if (unavailable != null) {
            return new Day(day, unavailable, List.of(), List.of());
        }
        LocalDate shown = day == null ? latest.tradeDate() : day;
        // Rights can differ from one estimate to the next, when the source of the portfolio changes.
        List<StoredEstimate> points = estimates.ofDay(plan.schemeId(), EquityMethod.VERSION, shown).stream()
                .filter(point -> gate.check(plan.categoryCode(), point) == null)
                .toList();
        return new Day(shown, null, points, points.stream().flatMap(gate::sources).distinct().toList());
    }

    private PlanEstimate estimate(PlanProfile plan, StoredEstimate stored, Map<LocalDate, NavPoint> bases, Gate gate) {
        LocalDate today = MarketTime.dateOf(clock.instant());
        NavPoint base = bases.get(stored.baseNavDate());
        BaseUnavailable missing = null;
        IndicativeNav value = null;
        if (stored.estimate().movement() != null) {
            missing = baseProblem(plan, base, stored.baseNavDate(), today);
            if (missing == null) {
                value = IndicativeNav.of(base, stored.estimate().movement());
            }
        }
        List<DataProvider> sources = new ArrayList<>(gate.sources(stored).toList());
        if (value != null && !sources.contains(base.source())) {
            sources.add(base.source());
        }
        DataProvider priceProvider = gate.usable().get(stored.priceProvider());
        FreshnessStatus freshness = access.freshness(stored.valuationTime(), priceProvider);
        boolean sessionEnded = freshness != FreshnessStatus.STALE
                && access.hasEnded(stored.tradeDate(), priceProvider);
        return new PlanEstimate(plan.schemeCode(), null, stored, freshness, sessionEnded,
                new Value(value, missing), sources);
    }

    /** An IDCW option can pay out on any day, which lowers its NAV. No source of payouts is approved. */
    private static BaseUnavailable baseProblem(PlanProfile plan, NavPoint base, LocalDate day, LocalDate today) {
        return switch (plan.option()) {
            case IDCW -> BaseUnavailable.PAYOUT_DATA_MISSING;
            case BONUS -> BaseUnavailable.OPTION_NOT_SUPPORTED;
            case null -> BaseUnavailable.OPTION_NOT_SUPPORTED;
            // An older NAV is never used instead, because the movement of the days between would be missing.
            case GROWTH -> base == null || !base.date().equals(day) ? BaseUnavailable.NO_NAV_OF_PREVIOUS_DAY
                    : base.source().allows(UsageRight.DERIVE, today) ? null : BaseUnavailable.NAV_NOT_PERMITTED;
        };
    }

    private static PlanProfile known(String schemeCode, PlanProfile plan) {
        if (plan == null) {
            throw new ResourceNotFoundException("No fund with the scheme code " + schemeCode + " is available.");
        }
        return plan;
    }

    /** Why there is nothing to show at all. A withheld estimate is shown as such, with its own reason. */
    public enum Unavailable {
        CATEGORY_NOT_SUPPORTED,
        NOT_CALCULATED,
        NOT_PERMITTED,
        /** The method has not passed its accuracy check yet. */
        NOT_RELEASED
    }

    /** Why there is a movement in percent, but no value in rupees. */
    public enum BaseUnavailable {
        NO_NAV_OF_PREVIOUS_DAY,
        NAV_NOT_PERMITTED,
        PAYOUT_DATA_MISSING,
        OPTION_NOT_SUPPORTED
    }

    /**
     * The official NAV of the previous trading day moved by the estimate. It is not an official NAV.
     *
     * @param base   unchanged, as published
     * @param change in rupees per unit
     */
    public record IndicativeNav(NavPoint base, BigDecimal value, BigDecimal change) {

        static IndicativeNav of(NavPoint base, BigDecimal movement) {
            BigDecimal value = base.value().multiply(BigDecimal.ONE.add(movement))
                    .setScale(NAV_DECIMALS, RoundingMode.HALF_EVEN);
            return new IndicativeNav(base, value,
                    value.subtract(base.value()).setScale(NAV_DECIMALS, RoundingMode.HALF_EVEN));
        }
    }

    /** @param indicativeNav null when unavailable says why, or when the estimate was withheld and both are null */
    public record Value(IndicativeNav indicativeNav, BaseUnavailable unavailable) {
    }

    /**
     * @param unavailable  null when there is an estimate, which can still be withheld. Otherwise the rest is empty
     * @param sessionEnded whether this is the last estimate of its session
     */
    public record PlanEstimate(String schemeCode, Unavailable unavailable, StoredEstimate stored,
            FreshnessStatus freshness, boolean sessionEnded, Value value, List<DataProvider> sources) {
    }

    public record Detail(PlanEstimate plan, List<EstimatedHolding> holdings) {
    }

    /** Why an estimate is not split into contributions. */
    public enum NoContributions {
        ESTIMATE_UNAVAILABLE,
        ESTIMATE_WITHHELD,
        /** The stored parts do not add up to the estimate. This is an error, so none of them is shown. */
        NOT_RECONCILED
    }

    /**
     * @param unavailable   null when there are contributions
     * @param industries    empty without contributions, or when too few shares have an industry
     * @param missing       shares without a usable price, the largest weight first
     */
    public record PlanContributions(PlanEstimate plan, NoContributions unavailable, Contributions contributions,
            IndustryContributions industries, List<EstimatedHolding> missing) {
    }

    /** @param day null when nothing is available and no day was asked for */
    public record Day(LocalDate day, Unavailable unavailable, List<StoredEstimate> estimates,
            List<DataProvider> sources) {
    }
}
