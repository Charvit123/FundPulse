package com.fundpulse.reconciliation.domain;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.fund.api.PlanProfile;
import com.fundpulse.fund.api.PlanType;
import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.fund.api.SchemeProfile;
import com.fundpulse.inav.api.FinishedEstimates;
import com.fundpulse.inav.api.FinishedEstimates.FinishedEstimate;
import com.fundpulse.inav.api.MarketEstimates;
import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.officialnav.api.OfficialNavReader;
import com.fundpulse.reconciliation.api.ReconciliationJob;
import com.fundpulse.reconciliation.domain.Reconciler.Plan;
import com.fundpulse.reconciliation.persistence.AccuracyRepository;
import com.fundpulse.reconciliation.persistence.ReconciliationRuns;
import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Compares the estimates of finished days with official NAVs. A comparison is stored as soon as the NAV is there. A day
 * without one is stored with its reason only when the NAV is overdue, and is compared later if the NAV still arrives.
 */
@Service
public class ReconciliationService implements ReconciliationJob {

    /** Trading days that every run looks at again, for late and corrected NAVs. */
    static final int DAYS_LOOKED_BACK = 10;
    static final int LONGEST_REACH_DAYS = 366;
    /** The prices of a delayed feed must all have arrived, so that the last estimate is really the last. */
    private static final Duration SETTLING_TIME = Duration.ofHours(1);
    private static final Duration LEASE = Duration.ofMinutes(5);
    /** Direct before Regular, because it is the plan without distribution costs. */
    private static final Comparator<PlanProfile> REPRESENTATIVE = Comparator
            .comparing(PlanProfile::plan, Comparator.nullsLast(Comparator.<PlanType>naturalOrder()))
            .thenComparing(PlanProfile::schemeCode);

    private static final Logger log = LoggerFactory.getLogger(ReconciliationService.class);

    private final SchemePlans schemes;
    private final MarketEstimates categories;
    private final FinishedEstimates estimates;
    private final OfficialNavReader navs;
    private final TradingCalendar calendar;
    private final DataProviders providers;
    private final AccuracyRepository results;
    private final ReconciliationRuns runs;
    private final Clock clock;

    ReconciliationService(SchemePlans schemes, MarketEstimates categories, FinishedEstimates estimates,
            OfficialNavReader navs, TradingCalendar calendar, DataProviders providers, AccuracyRepository results,
            ReconciliationRuns runs, Clock clock) {
        this.schemes = schemes;
        this.categories = categories;
        this.estimates = estimates;
        this.navs = navs;
        this.calendar = calendar;
        this.providers = providers;
        this.results = results;
        this.runs = runs;
        this.clock = clock;
    }

    void runOnSchedule() {
        run(null, false);
    }

    @Override
    public Run run(LocalDate from) {
        LocalDate today = MarketTime.dateOf(clock.instant());
        if (from != null && (from.isAfter(today) || from.isBefore(today.minusDays(LONGEST_REACH_DAYS)))) {
            throw new InvalidInputException("from", "must be a day of the last " + LONGEST_REACH_DAYS + " days");
        }
        return run(from, true);
    }

    private Run run(LocalDate from, boolean byOperator) {
        List<TradingSession> sessions = sessions(from);
        if (sessions.isEmpty()) {
            return new Run(Result.NOTHING_TO_DO, null, from, null, 0, 0, "There is no finished trading day to compare.");
        }
        LocalDate first = sessions.getFirst().date();
        LocalDate last = sessions.getLast().date();
        OptionalLong started = runs.start(byOperator, first, last, clock.instant(), LEASE);
        if (started.isEmpty()) {
            return new Run(Result.ALREADY_RUNNING, null, first, last, 0, 0, "Another run has not ended yet.");
        }
        long runId = started.getAsLong();
        int compared = 0;
        int excluded = 0;
        try {
            Funds funds = funds();
            for (TradingSession session : sessions) {
                for (EstimateBasis basis : EstimateBasis.values()) {
                    if (!runs.renew(runId, clock.instant(), LEASE)) {
                        log.error("Reconciliation run {} took too long and lost its lease", runId);
                        return new Run(Result.FAILED, runId, first, last, compared, excluded, "Lease expired");
                    }
                    List<AccuracyResult> changed = changed(session, basis, funds);
                    results.save(changed, runId, clock.instant());
                    int without = (int) changed.stream().filter(result -> result.exclusion() != null).count();
                    excluded += without;
                    compared += changed.size() - without;
                }
            }
        } catch (RuntimeException e) {
            log.error("Reconciliation run {} failed", runId, e);
            String message = "Unexpected error. The server log has the details.";
            runs.finish(runId, false, compared, excluded, message, clock.instant());
            return new Run(Result.FAILED, runId, first, last, compared, excluded, message);
        }
        runs.finish(runId, true, compared, excluded, null, clock.instant());
        log.info("Reconciliation run {} from {} to {}: {} compared, {} excluded", runId, first, last, compared, excluded);
        return new Run(Result.SUCCEEDED, runId, first, last, compared, excluded, null);
    }

    /** Finished sessions, oldest first. The first one that the calendar knows has no day before, so it is left out. */
    private List<TradingSession> sessions(LocalDate from) {
        Instant now = clock.instant();
        LocalDate today = MarketTime.dateOf(now);
        if (today.isAfter(calendar.holidaysKnownUntil())) {
            return List.of();
        }
        List<TradingSession> sessions = new ArrayList<>();
        Optional<TradingSession> next = calendar.sessionBefore(today.plusDays(1));
        while (next.isPresent() && (from == null ? sessions.size() < DAYS_LOOKED_BACK
                : !next.get().date().isBefore(from))) {
            TradingSession session = next.get();
            next = calendar.sessionBefore(session.date());
            if (next.isPresent() && !now.isBefore(session.endsAt().plus(SETTLING_TIME))) {
                sessions.addFirst(session);
            }
        }
        return sessions;
    }

    private Funds funds() {
        Set<String> supported = categories.supportedCategories();
        Set<Long> running = schemes.inCategories(supported).stream().filter(scheme -> !scheme.ended())
                .map(SchemeProfile::id).collect(Collectors.toSet());
        List<PlanProfile> growth = schemes.growthPlans(supported).stream()
                .filter(plan -> running.contains(plan.schemeId())).toList();
        Set<Long> representatives = growth.stream()
                .collect(Collectors.groupingBy(PlanProfile::schemeId, Collectors.minBy(REPRESENTATIVE)))
                .values().stream().flatMap(Optional::stream).map(PlanProfile::id).collect(Collectors.toSet());
        List<Plan> plans = growth.stream()
                .map(plan -> new Plan(plan.id(), plan.schemeId(), representatives.contains(plan.id()))).toList();
        Set<Long> schemeIds = plans.stream().map(Plan::schemeId).collect(Collectors.toSet());
        return new Funds(plans, schemeIds, estimates.firstDays(schemeIds, estimates.currentMethod()));
    }

    private List<AccuracyResult> changed(TradingSession session, EstimateBasis basis, Funds funds) {
        LocalDate day = session.date();
        // Before its first record, nobody tried to estimate the fund, so nothing is missing.
        List<Plan> plans = funds.plans().stream()
                .filter(plan -> funds.firstDays().containsKey(plan.schemeId())
                        && !funds.firstDays().get(plan.schemeId()).isAfter(day)).toList();
        if (plans.isEmpty()) {
            return List.of();
        }
        String method = estimates.currentMethod();
        Map<Long, FinishedEstimate> found = basis == EstimateBasis.LAST_INTRADAY
                ? estimates.lastIntraday(funds.schemeIds(), method, day)
                : estimates.fromOfficialCloses(funds.schemeIds(), method, day);
        LocalDate baseDate = calendar.sessionBefore(day).orElseThrow().date();
        List<Long> planIds = plans.stream().map(Plan::id).toList();
        Map<Long, Map<LocalDate, NavPoint>> values = navs.onOrBefore(planIds, List.of(baseDate, day));
        Set<String> permitted = permitted();
        LocalDate due = navs.expectedDate();
        boolean overdue = due != null && !day.isAfter(due);
        Map<Long, AccuracyResult> known = results.current(planIds, method, basis, day, day, false).stream()
                .collect(Collectors.toMap(AccuracyResult::planId, Function.identity()));

        List<AccuracyResult> changed = new ArrayList<>();
        for (Plan plan : plans) {
            Map<LocalDate, NavPoint> own = values.getOrDefault(plan.id(), Map.of());
            AccuracyResult result = Reconciler.reconcile(plan, session, basis, method, found.get(plan.schemeId()),
                    baseDate, exactly(own, baseDate), exactly(own, day), permitted);
            AccuracyResult before = known.get(plan.id());
            if (before == null ? result.exclusion() == null || overdue : replaces(result, before)) {
                changed.add(result);
            }
        }
        return changed;
    }

    /** A comparison is not lost because a source is unavailable for a while. Reading checks the rights again. */
    private static boolean replaces(AccuracyResult result, AccuracyResult before) {
        boolean losesComparison = before.exclusion() == null && result.exclusion() != null
                && result.exclusion() != Exclusion.LARGE_NAV_CHANGE;
        return !losesComparison && !result.sameAs(before);
    }

    /** The reader gives the latest NAV up to a day. An older one is not the NAV of the day. */
    private static NavPoint exactly(Map<LocalDate, NavPoint> navs, LocalDate day) {
        NavPoint nav = navs.get(day);
        return nav != null && nav.date().equals(day) ? nav : null;
    }

    private Set<String> permitted() {
        LocalDate today = MarketTime.dateOf(clock.instant());
        return providers.displayable().stream().filter(provider -> provider.allows(UsageRight.DERIVE, today))
                .map(DataProvider::code).collect(Collectors.toCollection(HashSet::new));
    }

    /** @param firstDays by fund. A fund without one has never been estimated */
    private record Funds(List<Plan> plans, Set<Long> schemeIds, Map<Long, LocalDate> firstDays) {
    }
}
