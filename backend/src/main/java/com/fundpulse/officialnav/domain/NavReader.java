package com.fundpulse.officialnav.domain;

import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.officialnav.api.OfficialNavReader;
import com.fundpulse.officialnav.persistence.OfficialNavRepository;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class NavReader implements OfficialNavReader {

    private final OfficialNavRepository navs;
    private final DataProviders providers;
    private final ExpectedNavDate expectedNavDate;

    NavReader(OfficialNavRepository navs, DataProviders providers, ExpectedNavDate expectedNavDate) {
        this.navs = navs;
        this.providers = providers;
        this.expectedNavDate = expectedNavDate;
    }

    @Override
    public List<NavPoint> series(long planId) {
        Map<String, DataProvider> visible = visible();
        return points(navs.series(planId, visible.keySet(), null, null), visible);
    }

    @Override
    public Map<Long, List<NavPoint>> between(Collection<Long> planIds, LocalDate from, LocalDate to) {
        Map<String, DataProvider> visible = visible();
        return navs.between(planIds, visible.keySet(), from, to).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> points(entry.getValue(), visible)));
    }

    @Override
    public List<NavPoint> newestFirst(long planId, LocalDate to, int limit, long offset) {
        Map<String, DataProvider> visible = visible();
        return points(navs.history(planId, visible.keySet(), null, to, limit, offset), visible);
    }

    @Override
    public long count(long planId, LocalDate from, LocalDate to) {
        return navs.count(planId, visible().keySet(), from, to);
    }

    @Override
    public Map<Long, Map<LocalDate, NavPoint>> onOrBefore(Collection<Long> planIds, Collection<LocalDate> days) {
        Map<String, DataProvider> visible = visible();
        Map<Long, Map<LocalDate, NavPoint>> found = new HashMap<>();
        navs.onOrBefore(planIds, Set.copyOf(days), visible.keySet()).forEach((key, nav) ->
                found.computeIfAbsent(key.planId(), plan -> new HashMap<>()).put(key.navDate(), point(nav, visible)));
        return found;
    }

    @Override
    public LocalDate expectedDate() {
        return expectedNavDate.now();
    }

    @Override
    public Map<Long, LocalDate> firstDates(Collection<Long> planIds) {
        return navs.firstDates(planIds, visible().keySet());
    }

    @Override
    public Map<Long, List<LocalDate>> largeChanges(Collection<Long> planIds) {
        return navs.largeChanges(planIds, visible().keySet());
    }

    private Map<String, DataProvider> visible() {
        return providers.displayable().stream().collect(Collectors.toMap(DataProvider::code, Function.identity()));
    }

    private static List<NavPoint> points(List<OfficialNav> navs, Map<String, DataProvider> visible) {
        return navs.stream().map(nav -> point(nav, visible)).toList();
    }

    /** The database guarantees that the published text and the stored number are equal. */
    private static NavPoint point(OfficialNav nav, Map<String, DataProvider> visible) {
        return new NavPoint(
                nav.navDate(), new BigDecimal(nav.value()), nav.value(), visible.get(nav.providerCode()));
    }
}
