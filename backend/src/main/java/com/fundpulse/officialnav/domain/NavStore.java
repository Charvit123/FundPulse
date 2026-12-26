package com.fundpulse.officialnav.domain;

import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.officialnav.api.NavBatch;
import com.fundpulse.officialnav.api.OfficialNavWriter;
import com.fundpulse.officialnav.persistence.OfficialNavRepository;
import com.fundpulse.officialnav.persistence.OfficialNavRepository.Current;
import com.fundpulse.officialnav.persistence.OfficialNavRepository.DayKey;
import com.fundpulse.officialnav.persistence.OfficialNavRepository.Revision;
import com.fundpulse.shared.api.MarketTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class NavStore implements OfficialNavWriter {

    private final SchemePlans plans;
    private final OfficialNavRepository navs;

    NavStore(SchemePlans plans, OfficialNavRepository navs) {
        this.plans = plans;
        this.navs = navs;
    }

    @Override
    @Transactional
    public Result save(NavBatch batch) {
        NavChecks.Checked checked = NavChecks.check(
                batch.records(), plans.byCode(), MarketTime.dateOf(batch.receivedAt()));
        Map<DayKey, Current> stored = navs.current(checked.valid());
        List<Revision> added = new ArrayList<>();
        List<Revision> corrected = new ArrayList<>();
        for (ValidNav nav : checked.valid()) {
            Current current = stored.get(new DayKey(nav.planId(), nav.navDate()));
            if (current == null) {
                added.add(new Revision(nav, 1));
            } else if (current.nav().compareTo(nav.nav()) != 0) {
                corrected.add(new Revision(nav, current.revision() + 1));
            }
        }
        navs.supersede(corrected);
        List<Revision> changes = new ArrayList<>(added);
        changes.addAll(corrected);
        // Oldest first, because each NAV is compared with the one before it.
        changes.sort(Comparator.comparing(change -> change.nav().navDate()));
        navs.insert(changes, batch);
        navs.markNextAgain(changes);
        return new Result(added.size(), corrected.size(),
                checked.valid().size() - changes.size(), checked.rejected());
    }
}
