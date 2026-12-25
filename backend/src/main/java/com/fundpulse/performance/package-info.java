/** Returns, rolling returns and benchmark comparison, from official NAV. */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {
        "shared :: api",
        "fund :: api",
        "officialnav :: api",
        "marketdata :: api",
        "calendar :: api"
})
package com.fundpulse.performance;
