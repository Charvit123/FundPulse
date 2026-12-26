package com.fundpulse.holdings.api;

import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedHolding;
import java.math.BigDecimal;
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

/**
 * What a disclosed portfolio is made of. Weights are fractions of net assets, as disclosed and never adjusted to 100%.
 * The method is {@link #METHODOLOGY} in docs/FINANCIAL_CALCULATIONS.md.
 *
 * @param lines             lines of the portfolio, including cash
 * @param linesWithoutWeight lines that no figure here includes
 * @param securities        positions apart from cash and derivatives
 * @param largest           weight of the largest position, or null without one
 * @param topFive           weight of the five largest positions together, or null without one
 * @param topTen            weight of the ten largest positions together, or null without one
 * @param top               the ten largest positions, largest first
 * @param equityWithoutIsin weight of Indian shares that cannot be compared with another portfolio
 * @param industries        of shares only, in the fund house's words, largest first
 */
public record PortfolioFigures(int lines, int linesWithoutWeight, int securities, BigDecimal largest,
        BigDecimal topFive, BigDecimal topTen, List<Position> top, BigDecimal equityWithoutIsin,
        List<Industry> industries) {

    /** Changes when a rule for concentration, industries, overlap or portfolio changes changes a published figure. */
    public static final String METHODOLOGY = "PORT-2";

    /** Below this, too many shares have no industry name for a statement about concentration or contribution. */
    private static final BigDecimal MINIMUM_NAMED = new BigDecimal("0.95");

    private static final int TOP = 10;
    private static final Set<AssetClass> NOT_SECURITIES = EnumSet.of(AssetClass.CASH, AssetClass.DERIVATIVE);
    private static final Set<AssetClass> SHARES = EnumSet.of(AssetClass.EQUITY, AssetClass.FOREIGN_EQUITY);

    /** @param name null when the file has only an ISIN */
    public record Position(String name, String isin, BigDecimal weight) {
    }

    /** @param name null for shares whose industry is not given */
    public record Industry(String name, BigDecimal weight) {
    }

    public static PortfolioFigures of(List<DisclosedHolding> holdings) {
        List<DisclosedHolding> known = holdings.stream().filter(holding -> holding.weight() != null).toList();
        List<Position> positions = positions(known);
        List<Position> top = positions.stream().limit(TOP).toList();
        return new PortfolioFigures(holdings.size(), holdings.size() - known.size(), positions.size(),
                top.isEmpty() ? null : top.getFirst().weight(),
                top.isEmpty() ? null : sum(top.stream().limit(5).map(Position::weight).toList()),
                top.isEmpty() ? null : sum(top.stream().map(Position::weight).toList()), top,
                sum(known.stream().filter(holding -> holding.assetClass() == AssetClass.EQUITY
                        && holding.isin() == null).map(DisclosedHolding::weight).toList()),
                industries(known));
    }

    /** Lines with the same ISIN are one position. Lines without an ISIN are never joined by name. */
    private static List<Position> positions(List<DisclosedHolding> holdings) {
        Map<Object, Position> positions = new LinkedHashMap<>();
        for (DisclosedHolding holding : holdings) {
            // An unknown kind of asset has no place in the set, so it counts.
            if (holding.assetClass() != null && NOT_SECURITIES.contains(holding.assetClass())) {
                continue;
            }
            Object key = holding.isin() != null ? holding.isin() : new Object();
            positions.merge(key, new Position(holding.name(), holding.isin(), holding.weight()), (one, other) ->
                    new Position(one.name() != null ? one.name() : other.name(), one.isin(),
                            one.weight().add(other.weight())));
        }
        return positions.values().stream()
                .filter(position -> position.weight().signum() > 0)
                .sorted(Comparator.comparing(Position::weight).reversed()
                        .thenComparing(Position::name, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    /** Names that differ only in letter case or spaces are one industry. */
    private static List<Industry> industries(List<DisclosedHolding> holdings) {
        Map<String, List<DisclosedHolding>> groups = new LinkedHashMap<>();
        holdings.stream()
                .filter(holding -> holding.assetClass() != null && SHARES.contains(holding.assetClass()))
                .forEach(holding -> groups.computeIfAbsent(nameKey(holding.industry()), key -> new ArrayList<>())
                        .add(holding));
        return groups.values().stream()
                .map(lines -> new Industry(lines.getFirst().industry(),
                        sum(lines.stream().map(DisclosedHolding::weight).toList())))
                .sorted(Comparator.comparing(Industry::weight).reversed()
                        .thenComparing(Industry::name, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    /**
     * Whether industry names cover enough of the shares. The limit is in docs/FINANCIAL_CALCULATIONS.md.
     *
     * @param named weight of the shares whose industry is given
     * @param all   weight of all shares
     */
    public static boolean areIndustriesComplete(BigDecimal named, BigDecimal all) {
        return all.signum() > 0 && named.compareTo(all.multiply(MINIMUM_NAMED)) >= 0;
    }

    /** Equal for names that differ only in letter case or spaces. Empty for a missing name. */
    public static String nameKey(String name) {
        return Objects.requireNonNullElse(name, "").toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").strip();
    }

    private static BigDecimal sum(Collection<BigDecimal> weights) {
        return weights.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
