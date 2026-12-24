package com.fundpulse;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModuleBoundaryTest {

    @Test
    void modulesUseOnlyEachOthersPublicApiAndHaveNoCycles() {
        ApplicationModules.of(FundPulseApplication.class).verify();
    }
}
