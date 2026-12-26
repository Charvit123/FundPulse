/** Returns, rolling returns and benchmark comparison, from official NAV. Never uses estimates. */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {
        "shared :: api",
        "sourcing :: api",
        "fund :: api",
        "officialnav :: api",
        "marketdata :: api",
        "calendar :: api"
})
package com.fundpulse.performance;
