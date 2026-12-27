package com.fundpulse.inav.domain;

import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.inav.persistence.EstimateRepository;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Whether estimates from real data may be shown, and for which categories. On one's own computer they can be shown
 * before the accuracy check. They are then marked as unverified, and the release itself stays open.
 */
@Component
class EstimateRelease {

    private final EstimateRepository estimates;
    private final SchemePlans plans;
    private final EstimateSettings settings;

    EstimateRelease(EstimateRepository estimates, SchemePlans plans, EstimateSettings settings) {
        this.estimates = estimates;
        this.plans = plans;
        this.settings = settings;
    }

    boolean mayBeShown(LocalDate today) {
        return settings.showUnverified() || estimates.isReleased(EquityMethod.VERSION, today);
    }

    /** Whether estimates from real data are shown although nobody has checked their accuracy. */
    boolean isUnverified(LocalDate today) {
        return settings.showUnverified() && !estimates.isReleased(EquityMethod.VERSION, today);
    }

    /**
     * The approved ones. Before the check, also every equity category: the method itself then still refuses funds with
     * too few Indian shares.
     */
    Set<String> categories() {
        Set<String> categories = new HashSet<>(estimates.supportedCategories(EquityMethod.VERSION));
        if (settings.showUnverified()) {
            categories.addAll(plans.equityCategories());
        }
        return categories;
    }
}
