/** Indicative NAV: eligibility, estimates, contribution and method versions. Never official NAV. */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {
        "shared :: api",
        "fund :: api",
        "officialnav :: api",
        "holdings :: api",
        "marketdata :: api",
        "calendar :: api",
        "sourcing :: api"
})
package com.fundpulse.inav;
