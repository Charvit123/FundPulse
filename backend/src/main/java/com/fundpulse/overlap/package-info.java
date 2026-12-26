/** Stock overlap between funds. */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {
        "shared :: api",
        "sourcing :: api",
        "fund :: api",
        "marketdata :: api",
        "holdings :: api"
})
package com.fundpulse.overlap;
