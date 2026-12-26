package com.fundpulse.performance.api;

import com.fundpulse.fund.api.PlanProfile;
import com.fundpulse.officialnav.api.NavPoint;
import java.time.LocalDate;
import java.util.List;

/**
 * The official NAVs that figures about returns may be calculated from, by the same rules as the returns themselves: only
 * Growth options, only sources that allow calculations, and one common end date.
 */
public interface ReturnHistory {

    /**
     * In the order of the codes.
     *
     * @param days how far before the end date NAVs are needed
     * @throws com.fundpulse.shared.api.ResourceNotFoundException for a code that is unknown or may not be shown
     */
    Histories histories(List<String> schemeCodes, int days);

    /** @param endDate the last day of all of them, or null when no plan has a usable NAV */
    record Histories(LocalDate endDate, List<PlanHistory> plans) {
    }

    /**
     * @param firstNavDate which can be before the first of the NAVs here. Null when no NAV is available
     * @param unavailable  why there are no NAVs, or null
     * @param navs         up to the end date, oldest first
     * @param largeChanges days whose NAV was more than 20% away from the one before it
     */
    record PlanHistory(PlanProfile plan, LocalDate firstNavDate, Unavailable unavailable, List<NavPoint> navs,
            List<LocalDate> largeChanges) {
    }
}
