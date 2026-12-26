package com.fundpulse.holdings.domain;

import com.fundpulse.fund.api.PlanProfile;
import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.holdings.persistence.HoldingsRepository;
import com.fundpulse.marketdata.api.SecurityEvent;
import com.fundpulse.marketdata.api.SecurityHistory;
import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.shared.api.ResourceNotFoundException;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Compares two disclosed portfolios of one fund. */
@Service
@Transactional(readOnly = true)
public class PortfolioChangeService {

    private final SchemePlans plans;
    private final HoldingsRepository repository;
    private final SecurityHistory history;
    private final DataProviders providers;
    private final Clock clock;

    PortfolioChangeService(SchemePlans plans, HoldingsRepository repository, SecurityHistory history,
            DataProviders providers, Clock clock) {
        this.plans = plans;
        this.repository = repository;
        this.history = history;
        this.providers = providers;
        this.clock = clock;
    }

    /**
     * @param from the day of the earlier portfolio, or null for the last one before the later
     * @param to   the day of the later portfolio, or null for the latest
     */
    public Comparison compare(String schemeCode, LocalDate from, LocalDate to) {
        PlanProfile plan = plans.findVisible(List.of(schemeCode)).get(schemeCode);
        if (plan == null) {
            throw new ResourceNotFoundException("No fund with the scheme code " + schemeCode + " is available.");
        }
        Map<String, DataProvider> usable = usable();
        LocalDate latest = repository.latestDate(plan.schemeId(), usable.keySet()).orElse(null);
        if (latest == null) {
            return Comparison.none(whyMissing(plan, usable), null);
        }
        LocalDate laterDay = to == null ? latest : to;
        if (from != null && !from.isBefore(laterDay)) {
            throw new InvalidInputException("from", "must be before " + laterDay);
        }
        Disclosure later = find(schemeCode, plan, laterDay, usable);
        Disclosure earlier = from == null
                ? repository.latestBefore(List.of(plan.schemeId()), laterDay, usable.keySet()).get(plan.schemeId())
                : find(schemeCode, plan, from, usable);
        if (earlier == null) {
            return Comparison.none(Unavailable.NO_EARLIER_PORTFOLIO, later);
        }
        Map<Long, List<Holding>> holdings = repository.holdingsOf(List.of(earlier.id(), later.id()));
        PortfolioChanges changes = PortfolioChanges.between(holdings.getOrDefault(earlier.id(), List.of()),
                holdings.getOrDefault(later.id(), List.of()), history.events(), later.asOf());
        return new Comparison(earlier, later, null, changes, Stream.concat(
                        Stream.of(earlier, later).map(disclosure -> usable.get(disclosure.providerCode())),
                        changes.holdings().stream().flatMap(change -> change.events().stream())
                                .map(SecurityEvent::source))
                .distinct().sorted(Comparator.comparing(DataProvider::code)).toList());
    }

    private Disclosure find(String schemeCode, PlanProfile plan, LocalDate day, Map<String, DataProvider> usable) {
        return repository.find(plan.schemeId(), day, usable.keySet()).orElseThrow(() ->
                new ResourceNotFoundException("No portfolio of " + schemeCode + " as of " + day + " is available."));
    }

    private Unavailable whyMissing(PlanProfile plan, Map<String, DataProvider> usable) {
        return repository.sourceOfAmc(plan.amcId())
                .map(source -> usable.containsKey(source) ? Unavailable.NOT_RECEIVED : Unavailable.NOT_PERMITTED)
                .orElse(Unavailable.AMC_NOT_COVERED);
    }

    /** Sources whose data may be shown and used in calculations. */
    private Map<String, DataProvider> usable() {
        LocalDate today = MarketTime.dateOf(clock.instant());
        return providers.displayable().stream().filter(provider -> provider.allows(UsageRight.DERIVE, today))
                .collect(Collectors.toMap(DataProvider::code, Function.identity()));
    }

    public enum Unavailable {
        /** FundPulse has no source for this fund house. */
        AMC_NOT_COVERED,
        /** There is a source, but its data may not be shown or used in calculations. */
        NOT_PERMITTED,
        /** The fund house is covered, but no portfolio of this fund was stored. */
        NOT_RECEIVED,
        /** There is nothing before the later portfolio to compare it with. */
        NO_EARLIER_PORTFOLIO
    }

    /**
     * @param earlier     null when unavailable says why there is no comparison
     * @param later       null when there is no portfolio at all
     * @param unavailable null when there is a comparison
     */
    public record Comparison(Disclosure earlier, Disclosure later, Unavailable unavailable, PortfolioChanges changes,
            List<DataProvider> sources) {

        static Comparison none(Unavailable reason, Disclosure later) {
            return new Comparison(null, later, reason, null, List.of());
        }
    }
}
