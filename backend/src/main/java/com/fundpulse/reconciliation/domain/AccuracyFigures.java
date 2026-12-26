package com.fundpulse.reconciliation.domain;

import com.fundpulse.reconciliation.domain.AccuracyStatistics.Observation;
import com.fundpulse.shared.api.Median;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Everything that is said about a set of results. All results are of one method and one basis.
 *
 * @param total      over all of them
 * @param groups     the same by coverage and by age of the portfolio, without empty groups
 * @param days       by trading day, oldest first, also days on which everything was excluded
 * @param exclusions how many results have no comparison, by reason
 */
public record AccuracyFigures(Summary total, List<Group> groups, List<Day> days, Map<Exclusion, Integer> exclusions) {

    static AccuracyFigures of(Collection<AccuracyResult> results) {
        Map<Exclusion, Integer> exclusions = new EnumMap<>(Exclusion.class);
        results.stream().filter(result -> result.exclusion() != null)
                .forEach(result -> exclusions.merge(result.exclusion(), 1, Integer::sum));
        List<Day> days = results.stream()
                .collect(Collectors.groupingBy(AccuracyResult::day, TreeMap::new, Collectors.toList()))
                .entrySet().stream().map(entry -> Day.of(entry.getKey(), entry.getValue())).toList();
        List<Group> groups = new ArrayList<>();
        for (GroupName name : GroupName.values()) {
            List<AccuracyResult> members = compared(results).stream().filter(name.contains).toList();
            if (!members.isEmpty()) {
                groups.add(new Group(name, Summary.of(members)));
            }
        }
        return new AccuracyFigures(Summary.of(results), groups, days, exclusions);
    }

    private static List<AccuracyResult> compared(Collection<AccuracyResult> results) {
        return results.stream().filter(result -> result.exclusion() == null).toList();
    }

    /**
     * @param comparisons funds times days with an error figure
     * @param days        different trading days among them
     * @param statistics  null when there are fewer than {@link AccuracyStatistics#MINIMUM_DAYS} days
     */
    public record Summary(int comparisons, int days, int funds, int excluded, AccuracyStatistics statistics) {

        static Summary of(Collection<AccuracyResult> results) {
            List<AccuracyResult> compared = AccuracyFigures.compared(results);
            return new Summary(compared.size(),
                    (int) compared.stream().map(AccuracyResult::day).distinct().count(),
                    (int) compared.stream().map(AccuracyResult::planId).distinct().count(),
                    results.size() - compared.size(),
                    AccuracyStatistics.of(compared.stream().map(Summary::observation).toList()));
        }

        private static Observation observation(AccuracyResult result) {
            return new Observation(result.planId(), result.day(), result.comparison().percentageError(),
                    result.comparison().noChangeError(), result.estimate().coverage(), result.portfolioAgeDays());
        }
    }

    public record Group(GroupName name, Summary summary) {
    }

    /** The limits are those of EQ-1: 95% for a complete coverage, and 45 days for the oldest portfolio. */
    public enum GroupName {
        COVERAGE_COMPLETE(result -> result.estimate().complete()),
        COVERAGE_PARTIAL(result -> !result.estimate().complete()),
        PORTFOLIO_UP_TO_15_DAYS(result -> result.portfolioAgeDays() <= 15),
        PORTFOLIO_16_TO_30_DAYS(result -> result.portfolioAgeDays() > 15 && result.portfolioAgeDays() <= 30),
        PORTFOLIO_OVER_30_DAYS(result -> result.portfolioAgeDays() > 30);

        private final Predicate<AccuracyResult> contains;

        GroupName(Predicate<AccuracyResult> contains) {
            this.contains = contains;
        }
    }

    /**
     * What happened on one day. It describes the day and is not a measure of accuracy.
     *
     * @param medianError    size of the error, without its sign. Null when nothing was compared, like medianNoChange
     * @param medianNoChange the same for a forecast that no NAV moves
     */
    public record Day(LocalDate day, int compared, int excluded, BigDecimal medianError, BigDecimal medianNoChange) {

        private static Day of(LocalDate day, List<AccuracyResult> results) {
            List<NavComparison> comparisons = AccuracyFigures.compared(results).stream().map(AccuracyResult::comparison)
                    .toList();
            return new Day(day, comparisons.size(), results.size() - comparisons.size(),
                    Median.of(comparisons.stream().map(one -> one.percentageError().abs()).toList()),
                    Median.of(comparisons.stream().map(one -> one.noChangeError().abs()).toList()));
        }
    }
}
