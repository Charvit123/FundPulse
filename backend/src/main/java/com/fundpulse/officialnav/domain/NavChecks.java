package com.fundpulse.officialnav.domain;

import com.fundpulse.fund.api.PlanIdentity;
import com.fundpulse.officialnav.api.NavRecord;
import com.fundpulse.officialnav.api.RejectedNav;
import com.fundpulse.officialnav.api.RejectedNav.Reason;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Decides which published NAVs can be stored, and for which plan. It never changes, rounds or guesses a value. */
final class NavChecks {

    /** Fits NUMERIC(18,6) exactly. */
    private static final Pattern VALUE = Pattern.compile("\\d{1,12}(\\.\\d{1,6})?");

    /** The first Indian mutual fund started in 1964, so an earlier date is a mistake. */
    private static final LocalDate EARLIEST = LocalDate.of(1964, 1, 1);

    private NavChecks() {
    }

    static Checked check(List<NavRecord> records, Map<String, PlanIdentity> plans, LocalDate today) {
        List<RejectedNav> rejected = new ArrayList<>();
        Map<PlanDay, List<Usable>> usable = new LinkedHashMap<>();
        for (NavRecord record : records) {
            PlanIdentity plan = plans.get(record.schemeCode());
            Reason problem = problem(record, plan, today);
            if (problem != null) {
                rejected.add(reject(record, problem));
            } else {
                usable.computeIfAbsent(new PlanDay(plan.id(), record.navDate()), day -> new ArrayList<>())
                        .add(new Usable(record, new BigDecimal(record.value())));
            }
        }
        List<ValidNav> valid = new ArrayList<>();
        usable.forEach((day, rows) -> {
            Usable first = rows.getFirst();
            if (rows.stream().allMatch(row -> row.nav().compareTo(first.nav()) == 0)) {
                valid.add(new ValidNav(day.planId(), day.date(), first.nav(), first.record().value()));
            } else {
                // Nothing says which row is right, so none is used.
                rows.forEach(row -> rejected.add(reject(row.record(), Reason.CONFLICTING_ROWS)));
            }
        });
        return new Checked(valid, rejected);
    }

    private static Reason problem(NavRecord record, PlanIdentity plan, LocalDate today) {
        if (record.navDate().isAfter(today)) {
            return Reason.FUTURE_DATE;
        }
        if (record.navDate().isBefore(EARLIEST)) {
            return Reason.INVALID_DATE;
        }
        if (!VALUE.matcher(record.value()).matches()) {
            return Reason.INVALID_VALUE;
        }
        if (new BigDecimal(record.value()).signum() == 0) {
            return Reason.ZERO_VALUE;
        }
        if (plan == null) {
            return Reason.UNKNOWN_SCHEME;
        }
        return contradict(record.isins(), plan.isins()) ? Reason.ISIN_MISMATCH : null;
    }

    /** ISINs can be missing on either side. They contradict each other only when both have some and share none. */
    private static boolean contradict(Collection<String> stated, Collection<String> known) {
        return !stated.isEmpty() && !known.isEmpty() && Collections.disjoint(stated, known);
    }

    private static RejectedNav reject(NavRecord record, Reason reason) {
        return new RejectedNav(record.schemeCode(), reason, record.sourceLine());
    }

    record Checked(List<ValidNav> valid, List<RejectedNav> rejected) {
    }

    private record PlanDay(long planId, LocalDate date) {
    }

    private record Usable(NavRecord record, BigDecimal nav) {
    }
}
