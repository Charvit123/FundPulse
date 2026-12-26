package com.fundpulse.sector.domain;

import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedHolding;
import com.fundpulse.holdings.api.PortfolioFigures;
import com.fundpulse.holdings.api.PortfolioFigures.Industry;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The sectors of one disclosed portfolio. A sector is an industry name in the fund house's words. Weights are fractions
 * of net assets. The method is {@link #METHODOLOGY} in docs/FINANCIAL_CALCULATIONS.md.
 *
 * @param sectors             from {@link PortfolioFigures}, largest first. The name is null for shares without one
 * @param shares              weight of all Indian and foreign shares
 * @param unnamed             weight of the shares without a sector
 * @param sharesWithoutWeight lines that no figure here includes
 * @param concentration       null when unavailable says why
 */
public record SectorProfile(List<Industry> sectors, BigDecimal shares, BigDecimal unnamed, long sharesWithoutWeight,
        Concentration concentration, NoConcentration unavailable) {

    /** Changes when a rule for sectors changes a published figure. */
    public static final String METHODOLOGY = "SECT-1";

    private static final int TOP = 3;
    private static final Set<AssetClass> SHARES = EnumSet.of(AssetClass.EQUITY, AssetClass.FOREIGN_EQUITY);

    /**
     * @param sectors  number of sectors with a name
     * @param largest  weight of the largest one
     * @param topThree weight of the three largest together, or of all when there are fewer
     */
    public record Concentration(int sectors, String largestName, BigDecimal largest, BigDecimal topThree) {
    }

    public enum NoConcentration {
        /** The portfolio has no shares with a weight. */
        NO_SHARES,
        /** Less than 95% of the shares, by weight, have a sector. Any of the others could change the ranking. */
        INDUSTRIES_INCOMPLETE
    }

    static SectorProfile of(List<DisclosedHolding> holdings) {
        List<Industry> sectors = PortfolioFigures.of(holdings).industries();
        List<Industry> named = sectors.stream().filter(SectorProfile::hasName).toList();
        BigDecimal shares = sum(sectors);
        BigDecimal namedWeight = sum(named);
        NoConcentration unavailable = shares.signum() <= 0 ? NoConcentration.NO_SHARES
                : PortfolioFigures.areIndustriesComplete(namedWeight, shares) ? null
                : NoConcentration.INDUSTRIES_INCOMPLETE;
        return new SectorProfile(sectors, shares, shares.subtract(namedWeight),
                holdings.stream().filter(holding -> holding.weight() == null && holding.assetClass() != null
                        && SHARES.contains(holding.assetClass())).count(),
                unavailable != null ? null : new Concentration(named.size(), named.getFirst().name(),
                        named.getFirst().weight(), sum(named.stream().limit(TOP).toList())), unavailable);
    }

    static boolean hasName(Industry sector) {
        return !PortfolioFigures.nameKey(sector.name()).isEmpty();
    }

    private static BigDecimal sum(List<Industry> sectors) {
        return sectors.stream().map(Industry::weight).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
