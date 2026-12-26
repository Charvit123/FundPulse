package com.fundpulse.holdings.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.domain.PortfolioChanges.Change;
import com.fundpulse.holdings.domain.PortfolioChanges.GroupChange;
import com.fundpulse.holdings.domain.PortfolioChanges.HoldingChange;
import com.fundpulse.holdings.domain.PortfolioChanges.QuantityChange;
import com.fundpulse.marketdata.api.SecurityEvent;
import com.fundpulse.marketdata.api.SecurityEvent.Kind;
import com.fundpulse.marketdata.api.SecurityEvents;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The first example is worked out in docs/FINANCIAL_CALCULATIONS.md. All holdings are invented. */
class PortfolioChangesTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 30);
    private static final String BANK = "INE000X01014";
    private static final String BANK_AFTER_SPLIT = "INE000X01022";
    private static final String STEEL = "INE111X01011";
    private static final String FOODS = "INE222X01018";
    private static final String MOTORS = "INE333X01015";

    @Test
    void sortsHoldingsByKindOfChange() {
        List<HoldingChange> changes = changes(
                List.of(share(BANK, "0.08"), share(STEEL, "0.05"), share(FOODS, "0.03"), share("INE444X01012", "0.02")),
                List.of(share(BANK, "0.095"), share(STEEL, "0.042"), share(MOTORS, "0.04"),
                        share("INE444X01012", "0.02009"))).holdings();

        assertThat(changes).extracting(HoldingChange::change, HoldingChange::isin).containsExactly(
                tuple(Change.NEW, MOTORS),
                tuple(Change.REMOVED, FOODS),
                tuple(Change.INCREASED, BANK),
                tuple(Change.DECREASED, STEEL),
                tuple(Change.UNCHANGED, "INE444X01012"));
        assertThat(changes.get(2).difference()).isEqualByComparingTo("0.015");
        assertThat(changes.get(3).difference()).isEqualByComparingTo("-0.008");
        // The other side has no weight, which is not zero.
        assertThat(changes.get(0).earlierWeight()).isNull();
        assertThat(changes.get(0).difference()).isNull();
        assertThat(changes.get(1).laterWeight()).isNull();
    }

    @Test
    void aDifferenceCountsFromOneHundredthOfAPoint() {
        assertThat(only(share(BANK, "0.0500"), share(BANK, "0.0501")).change()).isEqualTo(Change.INCREASED);
        assertThat(only(share(BANK, "0.0501"), share(BANK, "0.0500")).change()).isEqualTo(Change.DECREASED);
        assertThat(only(share(BANK, "0.0500"), share(BANK, "0.050099")).change()).isEqualTo(Change.UNCHANGED);
    }

    @Test
    void doesNotCompareAnUnknownWeight() {
        HoldingChange change = only(share(BANK, null), share(BANK, "0.05"));
        assertThat(change.change()).isEqualTo(Change.UNKNOWN);
        assertThat(change.difference()).isNull();
        // A listed share with a weight of zero is still there.
        assertThat(only(share(BANK, "0.05"), share(BANK, "0")).change()).isEqualTo(Change.DECREASED);
    }

    @Test
    void joinsLinesOfOneSecurityBeforeComparing() {
        List<HoldingChange> changes = changes(List.of(share(BANK, "0.03"), share(BANK, "0.02")),
                List.of(share(BANK, "0.05"))).holdings();
        assertThat(changes).singleElement().extracting(HoldingChange::change).isEqualTo(Change.UNCHANGED);
    }

    @Test
    void showsWhetherTheNumberOfSharesChanged() {
        assertThat(only(quantity(BANK, "100"), quantity(BANK, "100.0")).quantityChange())
                .isEqualTo(QuantityChange.SAME);
        assertThat(only(quantity(BANK, "100"), quantity(BANK, "120")).quantityChange())
                .isEqualTo(QuantityChange.MORE);
        assertThat(only(quantity(BANK, "100"), quantity(BANK, "80")).quantityChange())
                .isEqualTo(QuantityChange.FEWER);
        assertThat(only(quantity(BANK, "100"), quantity(BANK, null)).quantityChange()).isNull();
    }

    @Test
    void followsARecordedNewIsinAndDoesNotCompareItsQuantities() {
        SecurityEvents split = event(BANK, Kind.ISIN_CHANGED, DAY, BANK_AFTER_SPLIT);
        HoldingChange change = PortfolioChanges.between(List.of(quantity(BANK, "100")),
                List.of(quantity(BANK_AFTER_SPLIT, "1000")), split, DAY).holdings().getFirst();
        assertThat(change.change()).isEqualTo(Change.UNCHANGED);
        assertThat(change.isin()).isEqualTo(BANK_AFTER_SPLIT);
        assertThat(change.events()).hasSize(1);
        assertThat(change.quantityChange()).isNull();

        // Before the later day the event had not happened.
        assertThat(PortfolioChanges.between(List.of(share(BANK, "0.05")), List.of(share(BANK_AFTER_SPLIT, "0.05")),
                split, DAY.minusDays(1)).holdings()).hasSize(2);
    }

    @Test
    void addsUpMergedSharesAndKeepsDelistedOnes() {
        HoldingChange merged = PortfolioChanges.between(List.of(share(STEEL, "0.02"), share(BANK, "0.05")),
                List.of(share(BANK, "0.08")), event(STEEL, Kind.MERGED, DAY, BANK), DAY).holdings().getFirst();
        assertThat(merged.earlierWeight()).isEqualByComparingTo("0.07");
        assertThat(merged.difference()).isEqualByComparingTo("0.01");

        HoldingChange delisted = PortfolioChanges.between(List.of(share(STEEL, "0.02")), List.of(),
                event(STEEL, Kind.DELISTED, DAY, null), DAY).holdings().getFirst();
        assertThat(delisted.change()).isEqualTo(Change.REMOVED);
        assertThat(delisted.events()).extracting(SecurityEvent::kind).containsExactly(Kind.DELISTED);
    }

    @Test
    void pointsOutAPossibleNewIsinButDoesNotJoinTheTwo() {
        List<HoldingChange> changes = changes(List.of(share(BANK, "0.05"), share(FOODS, "0.05")),
                List.of(share(BANK_AFTER_SPLIT, "0.05"), share(MOTORS, "0.05"))).holdings();
        assertThat(changes).filteredOn(change -> change.possiblySameAs() != null)
                .extracting(HoldingChange::change, HoldingChange::isin, HoldingChange::possiblySameAs).containsExactly(
                tuple(Change.NEW, BANK_AFTER_SPLIT, BANK),
                tuple(Change.REMOVED, BANK, BANK_AFTER_SPLIT));

        // With two candidates, either could be meant.
        assertThat(changes(List.of(share(BANK, "0.05")),
                List.of(share(BANK_AFTER_SPLIT, "0.05"), share("INE000X01030", "0.05"))).holdings())
                .allMatch(change -> change.possiblySameAs() == null);
    }

    @Test
    void mentionsAnotherNameOnlyWhenItIsClearlyDifferent() {
        assertThat(only(named("Demo Bank Ltd."), named("DEMO BANK LIMITED")).earlierName()).isNull();
        HoldingChange renamed = only(named("Demo Bank Limited"), named("Example Finance Limited"));
        assertThat(renamed.earlierName()).isEqualTo("Demo Bank Limited");
        assertThat(renamed.name()).isEqualTo("Example Finance Limited");
        assertThat(renamed.change()).isEqualTo(Change.UNCHANGED);
    }

    @Test
    void keepsLinesWithoutAnIsinApartAndCashOnlyInTheAssetTypes() {
        PortfolioChanges changes = changes(
                List.of(line("Demo Unlisted", null, AssetClass.EQUITY, null, "0.02"),
                        line("TREPS", null, AssetClass.CASH, null, "0.05")),
                List.of(line("Demo Unlisted", null, AssetClass.EQUITY, null, "0.02"),
                        line("Index future", BANK, AssetClass.DERIVATIVE, null, "0.03"),
                        line("TREPS", null, AssetClass.CASH, null, "0.09")));
        assertThat(changes.holdings()).isEmpty();
        assertThat(changes.earlierUnmatched()).extracting(Holding::name).containsExactly("Demo Unlisted");
        assertThat(changes.laterUnmatched()).hasSize(1);
        assertThat(changes.assetClasses()).extracting(GroupChange::name, GroupChange::change).containsExactly(
                tuple("CASH", Change.INCREASED),
                tuple("DERIVATIVE", Change.NEW),
                tuple("EQUITY", Change.UNCHANGED));
    }

    @Test
    void comparesIndustriesOfSharesByName() {
        List<GroupChange> industries = changes(
                List.of(line("A", BANK, AssetClass.EQUITY, "Banks", "0.20"),
                        line("B", STEEL, AssetClass.EQUITY, "Banks", "0.05"),
                        line("C", FOODS, AssetClass.EQUITY, "Foods", "0.10"),
                        line("D", null, AssetClass.EQUITY, null, "0.01"),
                        line("Bond", MOTORS, AssetClass.DEBT, "Banks", "0.30")),
                List.of(line("A", BANK, AssetClass.EQUITY, "BANKS ", "0.28"),
                        line("E", MOTORS, AssetClass.EQUITY, "Autos", "0.09"),
                        line("F", STEEL, AssetClass.EQUITY, "Metals", null))).industries();
        assertThat(industries).extracting(GroupChange::name, GroupChange::change).containsExactly(
                tuple("BANKS ", Change.INCREASED),
                tuple("Foods", Change.REMOVED),
                tuple("Autos", Change.NEW),
                tuple(null, Change.REMOVED),
                tuple("Metals", Change.NEW));
        assertThat(industries.getFirst().difference()).isEqualByComparingTo("0.03");
        assertThat(industries.getLast().laterWeight()).isNull();
    }

    private static PortfolioChanges changes(List<Holding> earlier, List<Holding> later) {
        return PortfolioChanges.between(earlier, later, SecurityEvents.NONE, DAY);
    }

    private static HoldingChange only(Holding earlier, Holding later) {
        List<HoldingChange> changes = changes(List.of(earlier), List.of(later)).holdings();
        assertThat(changes).hasSize(1);
        return changes.getFirst();
    }

    private static SecurityEvents event(String isin, Kind kind, LocalDate day, String successor) {
        return new SecurityEvents(Map.of(isin, List.of(new SecurityEvent(isin, kind, day, successor, null))));
    }

    private static Holding share(String isin, String weight) {
        return line("Demo " + isin, isin, AssetClass.EQUITY, null, weight);
    }

    private static Holding named(String name) {
        return line(name, BANK, AssetClass.EQUITY, null, "0.05");
    }

    private static Holding quantity(String isin, String quantity) {
        return new Holding("Demo", isin, isin, AssetClass.EQUITY, null, null, null,
                quantity == null ? null : new BigDecimal(quantity), null, new BigDecimal("0.05"), null);
    }

    private static Holding line(String name, String isin, AssetClass type, String industry, String weight) {
        return new Holding(name, isin, isin, type, null, industry, null, null, null,
                weight == null ? null : new BigDecimal(weight), null);
    }
}
