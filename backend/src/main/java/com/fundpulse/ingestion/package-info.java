/** Jobs, raw files, validation, quarantine and provider adapters. Domain modules never use it. */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {
        "shared :: api",
        "fund :: api",
        "officialnav :: api",
        "marketdata :: api",
        "holdings :: api",
        "calendar :: api",
        "sourcing :: api"
})
package com.fundpulse.ingestion;
