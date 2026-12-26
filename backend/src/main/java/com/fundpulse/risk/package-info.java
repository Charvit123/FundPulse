/** Risk metrics from official NAVs. Never uses estimates. */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {
        "shared :: api",
        "sourcing :: api",
        "fund :: api",
        "officialnav :: api",
        "performance :: api",
        "marketdata :: api"
})
package com.fundpulse.risk;
