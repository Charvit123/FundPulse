/** Official NAV history and corrections. Never holds estimates. */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {
        "shared :: api",
        "fund :: api",
        "calendar :: api",
        "sourcing :: api"
})
package com.fundpulse.officialnav;
