/** Aligned view of two to five funds. */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {
        "shared :: api",
        "sourcing :: api",
        "fund :: api",
        "officialnav :: api",
        "performance :: api",
        "risk :: api",
        "holdings :: api",
        "overlap :: api"
})
package com.fundpulse.comparison;
