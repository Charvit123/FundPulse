/** Estimates compared with official NAV, and accuracy statistics. */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {
        "shared :: api",
        "fund :: api",
        "inav :: api",
        "officialnav :: api",
        "calendar :: api",
        "sourcing :: api"
})
package com.fundpulse.reconciliation;
