package com.fundpulse.reconciliation.domain;

import com.fundpulse.inav.api.FinishedEstimates.FinishedEstimate;
import com.fundpulse.officialnav.api.NavPoint;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * What is known about one plan, day and basis.
 *
 * @param representsFund whether the plan stands for its fund in figures over several funds
 * @param exclusion      null when there is a comparison
 * @param estimate       null when there is none
 * @param base           the official NAV of baseNavDate, or null when it is missing
 * @param official       the official NAV of the day, or null when it is missing
 */
public record AccuracyResult(long planId, LocalDate day, EstimateBasis basis, String method, boolean representsFund,
        Exclusion exclusion, FinishedEstimate estimate, LocalDate baseNavDate, Nav base, Nav official,
        NavComparison comparison) {

    /** Every source whose data is in it. */
    public Stream<String> providers() {
        return Stream.of(estimate == null ? null : estimate.priceProvider(),
                        estimate == null ? null : estimate.disclosureProvider(),
                        base == null ? null : base.provider(), official == null ? null : official.provider())
                .filter(Objects::nonNull).distinct();
    }

    /** How old the portfolio was on the day, or null without one. */
    public Integer portfolioAgeDays() {
        return estimate == null || estimate.disclosedOn() == null ? null
                : (int) ChronoUnit.DAYS.between(estimate.disclosedOn(), day);
    }

    /** Whether both say the same, whatever the number of zeros at the end of a decimal. */
    boolean sameAs(AccuracyResult other) {
        return exclusion == other.exclusion
                && representsFund == other.representsFund
                && Objects.equals(estimate == null ? null : estimate.withheldReason(),
                        other.estimate == null ? null : other.estimate.withheldReason())
                && equal(estimate == null ? null : estimate.movement(),
                        other.estimate == null ? null : other.estimate.movement())
                && Nav.same(base, other.base) && Nav.same(official, other.official);
    }

    private static boolean equal(BigDecimal one, BigDecimal other) {
        return one == null || other == null ? one == other : one.compareTo(other) == 0;
    }

    /** @param provider code of the source */
    public record Nav(BigDecimal value, String provider) {

        static Nav of(NavPoint point) {
            return point == null ? null : new Nav(point.value(), point.source().code());
        }

        private static boolean same(Nav one, Nav other) {
            return one == null || other == null ? one == other
                    : one.provider.equals(other.provider) && equal(one.value, other.value);
        }
    }
}
