package com.fundpulse.holdings.domain;

import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.PortfolioFigures;
import com.fundpulse.marketdata.api.SecurityEvent;
import com.fundpulse.marketdata.api.SecurityEvents;
import com.fundpulse.marketdata.api.SecurityEvents.Trace;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What differs between two disclosed portfolios of one fund. It says nothing about trades: a weight also changes when
 * prices do, and what happened between the two days is not known. The method is in docs/FINANCIAL_CALCULATIONS.md.
 *
 * @param holdings         securities with an ISIN, by kind of change and then by size
 * @param earlierUnmatched lines of the earlier portfolio without a valid ISIN, which cannot be followed
 * @param laterUnmatched   the same for the later portfolio
 * @param assetClasses     every line, including cash and derivatives
 * @param industries       shares only, in the fund house's words
 */
public record PortfolioChanges(List<HoldingChange> holdings, List<Holding> earlierUnmatched,
        List<Holding> laterUnmatched, List<GroupChange> assetClasses, List<GroupChange> industries) {

    /** Files give two decimals of a percentage, so a smaller difference is no change. */
    static final BigDecimal SMALLEST_CHANGE = new BigDecimal("0.0001");

    private static final Set<AssetClass> SHARES = EnumSet.of(AssetClass.EQUITY, AssetClass.FOREIGN_EQUITY);
    /** Lines about money or contracts, not about something that is held from one month to the next. */
    private static final Set<AssetClass> NOT_SECURITIES = EnumSet.of(AssetClass.CASH, AssetClass.DERIVATIVE);
    /** Country, company and kind of security. Only the serial number and the check digit follow. */
    private static final int ISIN_WITHOUT_SERIAL = 9;

    /** In the order in which they are shown. */
    public enum Change {
        /** Only in the later portfolio. */
        NEW,
        /** Only in the earlier portfolio. */
        REMOVED,
        INCREASED,
        DECREASED,
        /** Less than 0.01 percentage points. */
        UNCHANGED,
        /** In both, but a weight is not known. */
        UNKNOWN
    }

    /** Of the disclosed number of shares or units, which is not adjusted for splits and bonus issues. */
    public enum QuantityChange {
        MORE, FEWER, SAME
    }

    /**
     * @param isin            on the later day
     * @param name            as in the later portfolio, or else the earlier
     * @param earlierName     only when the earlier file has a clearly different name for it
     * @param earlierWeight   fraction of net assets, or null when not held or not known
     * @param difference      of the weights, or null unless both are known
     * @param quantityChange  null when a quantity is not known or an event makes them incomparable
     * @param events          recorded events up to the later day, such as a new ISIN
     * @param possiblySameAs  for a new or removed share, the ISIN of the only one on the other side with the same
     *                        company code. It can be the same share after a split, but no source confirms it
     */
    public record HoldingChange(Change change, String isin, String name, String earlierName, AssetClass assetClass,
            String industry, BigDecimal earlierWeight, BigDecimal laterWeight, BigDecimal difference,
            BigDecimal earlierQuantity, BigDecimal laterQuantity, QuantityChange quantityChange,
            List<SecurityEvent> events, String possiblySameAs) {
    }

    /** @param name null for lines without a known group */
    public record GroupChange(Change change, String name, BigDecimal earlierWeight, BigDecimal laterWeight,
            BigDecimal difference) {
    }

    static PortfolioChanges between(
            List<Holding> earlier, List<Holding> later, SecurityEvents events, LocalDate laterDay) {
        Map<String, Position> before = positions(earlier, events, laterDay);
        Map<String, Position> after = positions(later, events, laterDay);
        Set<String> isins = new TreeSet<>(before.keySet());
        isins.addAll(after.keySet());
        List<HoldingChange> changes = isins.stream()
                .map(isin -> holding(isin, before.get(isin), after.get(isin))).toList();
        return new PortfolioChanges(withPossibleSuccessors(changes).stream()
                .sorted(Comparator.comparing(HoldingChange::change)
                        .thenComparing(PortfolioChanges::size, Comparator.reverseOrder())
                        .thenComparing(HoldingChange::isin)).toList(),
                unmatched(earlier), unmatched(later),
                groups(earlier, later, holding -> holding.assetClass() == null ? null : holding.assetClass().name()),
                groups(shares(earlier), shares(later), Holding::industry));
    }

    private static HoldingChange holding(String isin, Position before, Position after) {
        Position shown = after != null ? after : before;
        BigDecimal earlierWeight = before == null ? null : before.weight();
        BigDecimal laterWeight = after == null ? null : after.weight();
        List<SecurityEvent> events = Stream.of(before, after).filter(Objects::nonNull)
                .flatMap(position -> position.events().stream()).distinct().toList();
        return new HoldingChange(change(before != null, earlierWeight, after != null, laterWeight), isin,
                shown.name() != null || before == null ? shown.name() : before.name(),
                before != null && after != null && differ(before.name(), after.name()) ? before.name() : null,
                shown.assetClass(), shown.industry(), earlierWeight, laterWeight,
                difference(earlierWeight, laterWeight), before == null ? null : before.quantity(),
                after == null ? null : after.quantity(),
                before == null || after == null || !events.isEmpty() ? null
                        : quantityChange(before.quantity(), after.quantity()), events, null);
    }

    private static Change change(boolean wasThere, BigDecimal earlier, boolean isThere, BigDecimal later) {
        if (!wasThere) {
            return Change.NEW;
        }
        if (!isThere) {
            return Change.REMOVED;
        }
        BigDecimal difference = difference(earlier, later);
        if (difference == null) {
            return Change.UNKNOWN;
        }
        if (difference.abs().compareTo(SMALLEST_CHANGE) < 0) {
            return Change.UNCHANGED;
        }
        return difference.signum() > 0 ? Change.INCREASED : Change.DECREASED;
    }

    private static BigDecimal difference(BigDecimal earlier, BigDecimal later) {
        return earlier == null || later == null ? null : later.subtract(earlier);
    }

    private static QuantityChange quantityChange(BigDecimal earlier, BigDecimal later) {
        if (earlier == null || later == null) {
            return null;
        }
        int order = later.compareTo(earlier);
        return order > 0 ? QuantityChange.MORE : order < 0 ? QuantityChange.FEWER : QuantityChange.SAME;
    }

    /** The difference where there is one, and otherwise the only weight. */
    private static BigDecimal size(HoldingChange change) {
        return Stream.of(change.change() == Change.UNCHANGED ? null : change.difference(), change.laterWeight(),
                        change.earlierWeight())
                .filter(Objects::nonNull).findFirst().map(BigDecimal::abs).orElse(BigDecimal.ZERO);
    }

    /** A split gives a share a new serial number. Several candidates would be a guess, so they are not named. */
    private static List<HoldingChange> withPossibleSuccessors(List<HoldingChange> changes) {
        Map<Change, Map<String, List<HoldingChange>>> candidates = changes.stream()
                .filter(change -> change.assetClass() == AssetClass.EQUITY && change.isin().startsWith("IN"))
                .collect(Collectors.groupingBy(HoldingChange::change,
                        Collectors.groupingBy(change -> change.isin().substring(0, ISIN_WITHOUT_SERIAL))));
        Map<String, List<HoldingChange>> added = candidates.getOrDefault(Change.NEW, Map.of());
        Map<String, List<HoldingChange>> removed = candidates.getOrDefault(Change.REMOVED, Map.of());
        Map<String, String> sameAs = new HashMap<>();
        added.forEach((company, one) -> {
            List<HoldingChange> other = removed.getOrDefault(company, List.of());
            if (one.size() == 1 && other.size() == 1) {
                sameAs.put(one.getFirst().isin(), other.getFirst().isin());
                sameAs.put(other.getFirst().isin(), one.getFirst().isin());
            }
        });
        return changes.stream().map(change -> !sameAs.containsKey(change.isin()) ? change
                : new HoldingChange(change.change(), change.isin(), change.name(), change.earlierName(),
                        change.assetClass(), change.industry(), change.earlierWeight(), change.laterWeight(),
                        change.difference(), change.earlierQuantity(), change.laterQuantity(),
                        change.quantityChange(), change.events(), sameAs.get(change.isin()))).toList();
    }

    /** Small differences in how a name is written are not worth a remark. */
    private static boolean differ(String one, String other) {
        return one != null && other != null && !plainName(one).equals(plainName(other));
    }

    private static String plainName(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("\\b(limited|ltd|the)\\b", "")
                .replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private static boolean isSecurity(Holding holding) {
        return holding.assetClass() == null || !NOT_SECURITIES.contains(holding.assetClass());
    }

    private static List<Holding> unmatched(List<Holding> holdings) {
        return holdings.stream().filter(holding -> holding.isin() == null && isSecurity(holding)).toList();
    }

    private static List<Holding> shares(List<Holding> holdings) {
        return holdings.stream()
                .filter(holding -> holding.assetClass() != null && SHARES.contains(holding.assetClass()))
                .toList();
    }

    private static Map<String, Position> positions(List<Holding> holdings, SecurityEvents events, LocalDate day) {
        Map<String, Position> positions = new HashMap<>();
        holdings.stream().filter(holding -> holding.isin() != null && isSecurity(holding)).forEach(holding -> {
            Trace trace = events.trace(holding.isin(), day);
            positions.merge(trace.isin(), new Position(holding.name(), holding.assetClass(), holding.industry(),
                    holding.weight(), holding.quantity(), trace.passed()), Position::plus);
        });
        return positions;
    }

    /** A group without any line on one side has no weight there. It is not shown as zero. */
    private static List<GroupChange> groups(
            List<Holding> earlier, List<Holding> later, Function<Holding, String> group) {
        Map<String, Group> before = groups(earlier, group);
        Map<String, Group> after = groups(later, group);
        Set<String> keys = new TreeSet<>(before.keySet());
        keys.addAll(after.keySet());
        return keys.stream().map(key -> {
            Group one = before.get(key);
            Group other = after.get(key);
            BigDecimal earlierWeight = one == null ? null : one.weight();
            BigDecimal laterWeight = other == null ? null : other.weight();
            return new GroupChange(change(one != null, earlierWeight, other != null, laterWeight),
                    (other == null ? one : other).name(), earlierWeight, laterWeight,
                    difference(earlierWeight, laterWeight));
        }).sorted(Comparator.comparing(PortfolioChanges::largest).reversed()
                .thenComparing(GroupChange::name, Comparator.nullsLast(Comparator.naturalOrder()))).toList();
    }

    /** Null as the weight of a group in which no line has one. */
    private static Map<String, Group> groups(List<Holding> holdings, Function<Holding, String> group) {
        Map<String, List<Holding>> lines = new LinkedHashMap<>();
        holdings.forEach(holding -> lines.computeIfAbsent(
                PortfolioFigures.nameKey(group.apply(holding)), key -> new ArrayList<>()).add(holding));
        Map<String, Group> groups = new HashMap<>();
        lines.forEach((key, members) -> groups.put(key, new Group(group.apply(members.getFirst()), sum(members))));
        return groups;
    }

    private static BigDecimal sum(Collection<Holding> holdings) {
        return holdings.stream().map(Holding::weight).filter(Objects::nonNull).reduce(BigDecimal::add).orElse(null);
    }

    private static BigDecimal largest(GroupChange change) {
        return Stream.of(change.earlierWeight(), change.laterWeight()).filter(Objects::nonNull)
                .max(Comparator.naturalOrder()).orElse(BigDecimal.ZERO);
    }

    private record Group(String name, BigDecimal weight) {
    }

    /** All lines of one security. A weight or quantity is null when that of any line is not known. */
    private record Position(String name, AssetClass assetClass, String industry, BigDecimal weight,
            BigDecimal quantity, List<SecurityEvent> events) {

        Position plus(Position other) {
            return new Position(name != null ? name : other.name, assetClass != null ? assetClass : other.assetClass,
                    industry != null ? industry : other.industry, add(weight, other.weight),
                    add(quantity, other.quantity),
                    Stream.concat(events.stream(), other.events.stream()).distinct().toList());
        }

        private static BigDecimal add(BigDecimal one, BigDecimal other) {
            return one == null || other == null ? null : one.add(other);
        }
    }
}
