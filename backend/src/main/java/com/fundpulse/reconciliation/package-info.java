/** Estimates compared with official NAV, and accuracy statistics. */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {
        "shared :: api",
        "inav :: api",
        "officialnav :: api",
        "marketdata :: api",
        "calendar :: api"
})
package com.fundpulse.reconciliation;
