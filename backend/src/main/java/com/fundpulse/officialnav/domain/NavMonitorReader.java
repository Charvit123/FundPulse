package com.fundpulse.officialnav.domain;

import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.officialnav.api.NavMonitor;
import com.fundpulse.officialnav.persistence.OfficialNavRepository;
import com.fundpulse.officialnav.persistence.OfficialNavRepository.Reach;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class NavMonitorReader implements NavMonitor {

    private final OfficialNavRepository navs;
    private final SchemePlans plans;
    private final ExpectedNavDate expectedNavDate;

    NavMonitorReader(OfficialNavRepository navs, SchemePlans plans, ExpectedNavDate expectedNavDate) {
        this.navs = navs;
        this.plans = plans;
        this.expectedNavDate = expectedNavDate;
    }

    @Override
    public Snapshot snapshot() {
        LocalDate expected = expectedNavDate.now();
        Reach reach = navs.reach(plans.running().planIds(), expected);
        return new Snapshot(expected, reach.latestDate(), reach.lastReceivedAt(), reach.plans(), reach.upToDate(),
                reach.withNav() - reach.upToDate(), reach.plans() - reach.withNav());
    }
}
