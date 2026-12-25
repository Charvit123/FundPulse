/** Operators, login, audit log and operator endpoints. No public accounts. */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {
        "shared :: api",
        "ingestion :: api",
        "sourcing :: api",
        "inav :: api",
        "reconciliation :: api",
        "holdings :: api",
        "marketdata :: api",
        "fund :: api"
})
package com.fundpulse.admin;
