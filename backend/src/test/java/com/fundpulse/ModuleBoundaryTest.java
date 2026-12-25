package com.fundpulse;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** Each module's package-info.java lists the modules it may use, following SYSTEM_ARCHITECTURE.md section 4.1. */
class ModuleBoundaryTest {

    private final ApplicationModules modules = ApplicationModules.of(FundPulseApplication.class);

    @Test
    void modulesUseOnlyThePublicApiOfAllowedModulesAndHaveNoCycles() {
        modules.verify();
    }

    @Test
    void allApprovedModulesExist() {
        assertThat(modules.stream().map(module -> module.getIdentifier().toString())).containsExactlyInAnyOrder(
                "shared", "sourcing", "calendar", "fund", "officialnav", "marketdata", "holdings", "inav",
                "reconciliation", "performance", "risk", "overlap", "sector", "comparison", "marketoverview",
                "ingestion", "admin");
    }
}
