package com.fundpulse.officialnav.api;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Reads the current official NAV of each day, from sources that may be shown. Days without a NAV are never filled in. */
public interface OfficialNavReader {

    /** Every NAV of the plan, oldest first. */
    List<NavPoint> series(long planId);

    /** NAVs between two days, oldest first. A plan without any is absent. */
    Map<Long, List<NavPoint>> between(Collection<Long> planIds, LocalDate from, LocalDate to);

    /** NAVs up to a day, newest first. */
    List<NavPoint> newestFirst(long planId, LocalDate to, int limit, long offset);

    /** @param from first day, or null for no limit */
    long count(long planId, LocalDate from, LocalDate to);

    /** For each plan and each day, the NAV of that day or else the latest one before it. Absent when there is none. */
    Map<Long, Map<LocalDate, NavPoint>> onOrBefore(Collection<Long> planIds, Collection<LocalDate> days);

    /** The latest trading day whose NAV should have arrived by now, or null when the calendar does not reach back. */
    LocalDate expectedDate();

    /** The first NAV date of each plan that has one. */
    Map<Long, LocalDate> firstDates(Collection<Long> planIds);

    /** Days whose NAV was more than 20% away from the one before it, for each plan that has any. */
    Map<Long, List<LocalDate>> largeChanges(Collection<Long> planIds);
}
