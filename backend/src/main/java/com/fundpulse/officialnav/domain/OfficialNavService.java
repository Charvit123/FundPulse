package com.fundpulse.officialnav.domain;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.officialnav.persistence.OfficialNavRepository;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.shared.api.ResourceNotFoundException;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads official NAVs. It returns only what the source allows FundPulse to show, and never an estimate. */
@Service
@Transactional(readOnly = true)
public class OfficialNavService {

    /** A trading day's NAV should have arrived by this time on the next day. */
    static final LocalTime DUE_NEXT_DAY = LocalTime.of(11, 0);

    private final SchemePlans plans;
    private final OfficialNavRepository navs;
    private final DataProviders providers;
    private final TradingCalendar calendar;
    private final Clock clock;

    OfficialNavService(SchemePlans plans, OfficialNavRepository navs, DataProviders providers,
            TradingCalendar calendar, Clock clock) {
        this.plans = plans;
        this.navs = navs;
        this.providers = providers;
        this.calendar = calendar;
        this.clock = clock;
    }

    public Latest latest(String schemeCode) {
        long plan = plan(schemeCode);
        Map<String, DataProvider> visible = visibleProviders();
        LocalDate expected = expectedNavDate();
        return navs.latest(plan, visible.keySet())
                .map(nav -> new Latest(nav, expected, expected == null ? null : nav.navDate().isBefore(expected),
                        sourcesOf(List.of(nav), visible)))
                .orElseGet(() -> new Latest(null, expected, null, List.of()));
    }

    /** Days without a published NAV are missing from the list. They are never filled in. */
    public History history(String schemeCode, LocalDate from, LocalDate to, int page, int size) {
        long plan = plan(schemeCode);
        Map<String, DataProvider> visible = visibleProviders();
        List<OfficialNav> found = navs.history(plan, visible.keySet(), from, to, size, (long) page * size);
        return new History(found, navs.count(plan, visible.keySet(), from, to), sourcesOf(found, visible));
    }

    /** Every NAV in the period, oldest first, for charts. */
    public Series series(String schemeCode, LocalDate from, LocalDate to) {
        Map<String, DataProvider> visible = visibleProviders();
        List<OfficialNav> found = navs.series(plan(schemeCode), visible.keySet(), from, to);
        return new Series(found, sourcesOf(found, visible));
    }

    private long plan(String schemeCode) {
        return plans.findVisible(schemeCode).orElseThrow(() -> new ResourceNotFoundException(
                "No fund with the scheme code " + schemeCode + " is available."));
    }

    /** The latest trading day whose NAV should be here by now, or null when the calendar does not reach back. */
    private LocalDate expectedNavDate() {
        ZonedDateTime now = clock.instant().atZone(MarketTime.IST);
        LocalDate dayAfter = now.toLocalTime().isBefore(DUE_NEXT_DAY) ? now.toLocalDate().minusDays(1)
                : now.toLocalDate();
        return calendar.sessionBefore(dayAfter).map(TradingSession::date).orElse(null);
    }

    private Map<String, DataProvider> visibleProviders() {
        return providers.displayable().stream().collect(Collectors.toMap(DataProvider::code, Function.identity()));
    }

    private static List<DataProvider> sourcesOf(Collection<OfficialNav> navs, Map<String, DataProvider> visible) {
        return navs.stream().map(OfficialNav::providerCode).distinct().sorted().map(visible::get).toList();
    }

    /**
     * @param nav          null when none was received or it may not be shown
     * @param expectedDate latest trading day whose NAV was due, or null when unknown
     * @param late         whether the NAV is older than that day, or null when that cannot be said
     */
    public record Latest(OfficialNav nav, LocalDate expectedDate, Boolean late, List<DataProvider> sources) {
    }

    public record Series(List<OfficialNav> navs, List<DataProvider> sources) {
    }

    public record History(List<OfficialNav> navs, long total, List<DataProvider> sources) {
    }
}
