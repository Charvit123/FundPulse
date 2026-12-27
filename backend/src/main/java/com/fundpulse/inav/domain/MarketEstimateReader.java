package com.fundpulse.inav.domain;

import com.fundpulse.inav.api.MarketEstimates;
import com.fundpulse.inav.domain.EstimateAccess.Gate;
import com.fundpulse.inav.persistence.EstimateRepository;
import com.fundpulse.inav.persistence.EstimateRepository.Shown;
import com.fundpulse.inav.persistence.EstimateRuns;
import com.fundpulse.marketdata.api.FreshnessStatus;
import com.fundpulse.shared.api.Median;
import com.fundpulse.sourcing.api.DataProvider;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class MarketEstimateReader implements MarketEstimates {

    private final EstimateRepository estimates;
    private final EstimateRelease release;
    private final EstimateRuns runs;
    private final EstimateAccess access;

    MarketEstimateReader(EstimateRepository estimates, EstimateRelease release, EstimateRuns runs, EstimateAccess access) {
        this.estimates = estimates;
        this.release = release;
        this.runs = runs;
        this.access = access;
    }

    @Override
    public Set<String> supportedCategories() {
        return release.categories();
    }

    @Override
    public boolean areUnverified() {
        return access.isUnverified();
    }

    @Override
    public MarketDay latest(Collection<Long> schemeIds) {
        if (schemeIds.isEmpty()) {
            return without(Unavailable.NO_SUPPORTED_FUNDS);
        }
        // Only a finished run, so that figures over all funds never mix two moments.
        Instant valuation = runs.latestFinished(EquityMethod.VERSION).orElse(null);
        if (valuation == null) {
            return without(Unavailable.NOT_CALCULATED);
        }
        Gate gate = access.gate();
        Map<Long, StoredEstimate> found = estimates.at(schemeIds, EquityMethod.VERSION, valuation).stream()
                .collect(Collectors.toMap(StoredEstimate::schemeId, Function.identity()));
        Map<String, Integer> missing = new TreeMap<>();
        schemeIds.forEach(scheme -> {
            String reason = reason(gate, found.get(scheme));
            if (reason != null) {
                missing.merge(reason, 1, Integer::sum);
            }
        });
        List<StoredEstimate> permitted = found.values().stream().filter(estimate -> gate.check(estimate) == null)
                .toList();
        if (permitted.isEmpty()) {
            return without(found.values().stream().map(gate::check).min(Comparator.naturalOrder())
                    .map(reason -> Unavailable.valueOf(reason.name())).orElse(Unavailable.NOT_CALCULATED));
        }
        Basis basis = basis(permitted, gate);
        List<FundMovement> funds = permitted.stream().filter(estimate -> estimate.estimate().movement() != null)
                .map(MarketEstimateReader::movement).toList();
        return new MarketDay(null, EquityMethod.VERSION, basis, funds, missing,
                Median.of(funds.stream().map(FundMovement::movement).toList()),
                estimates.mediansOfDay(schemeIds, EquityMethod.VERSION, basis.tradeDate(), valuation, shown(gate)),
                sectors(funds, basis.tradeDate(), gate),
                permitted.stream().flatMap(gate::sources).distinct()
                        .sorted(Comparator.comparing(DataProvider::code)).toList());
    }

    @Override
    public Map<Long, Map<Instant, BigDecimal>> courses(Collection<Long> schemeIds, LocalDate day, Instant until) {
        return schemeIds.isEmpty() ? Map.of()
                : estimates.courses(schemeIds, EquityMethod.VERSION, day, until, shown(access.gate()));
    }

    private static String reason(Gate gate, StoredEstimate estimate) {
        var blocked = gate.check(estimate);
        if (blocked != null) {
            return blocked.name();
        }
        WithheldReason withheld = estimate.estimate().reason();
        return withheld == null ? null : withheld.name();
    }

    private Basis basis(List<StoredEstimate> permitted, Gate gate) {
        StoredEstimate any = permitted.getFirst();
        DataProvider prices = gate.usable().get(any.priceProvider());
        FreshnessStatus freshness = access.freshness(any.valuationTime(), prices);
        return new Basis(any.tradeDate(), any.valuationTime(),
                permitted.stream().map(StoredEstimate::calculatedAt).max(Comparator.naturalOrder()).orElseThrow(),
                freshness, freshness != FreshnessStatus.STALE && access.hasEnded(any.tradeDate(), prices),
                prices.declaredDelay().toMinutes());
    }

    private static FundMovement movement(StoredEstimate stored) {
        Estimate estimate = stored.estimate();
        return new FundMovement(stored.schemeId(), estimate.movement(), estimate.coverage(),
                estimate.status() == Estimate.Status.COMPLETE, stored.disclosedOn());
    }

    /**
     * From each fund's newest estimate of the day, because only that one keeps all its shares. While a run is under way,
     * some of them are one step newer than the other figures.
     */
    private SectorDay sectors(List<FundMovement> funds, LocalDate tradeDate, Gate gate) {
        List<Long> newest = estimates.latest(funds.stream().map(FundMovement::schemeId).toList(), EquityMethod.VERSION)
                .values().stream()
                .filter(estimate -> estimate.tradeDate().equals(tradeDate) && gate.check(estimate) == null
                        && estimate.estimate().movement() != null)
                .map(StoredEstimate::id).toList();
        return SectorMovements.of(estimates.sectorParts(newest));
    }

    private static Shown shown(Gate gate) {
        return new Shown(gate.usable().keySet(), gate.usable().values().stream().filter(DataProvider::synthetic)
                .map(DataProvider::code).collect(Collectors.toSet()), gate.released());
    }

    private static MarketDay without(Unavailable reason) {
        return new MarketDay(reason, EquityMethod.VERSION, null, List.of(), Map.of(), null, List.of(),
                new SectorDay(0, 0, List.of()), List.of());
    }
}
