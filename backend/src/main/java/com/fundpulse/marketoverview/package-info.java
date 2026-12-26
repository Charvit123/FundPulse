/** Dashboard and category summaries. */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {
        "shared :: api",
        "fund :: api",
        "officialnav :: api",
        "marketdata :: api",
        "holdings :: api",
        "performance :: api",
        "inav :: api",
        "calendar :: api",
        "sourcing :: api"
})
package com.fundpulse.marketoverview;
