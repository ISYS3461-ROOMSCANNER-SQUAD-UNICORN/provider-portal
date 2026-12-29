/** property business module. Expose interfaces and DTOs here; implementations go in internal. */
@org.springframework.modulith.ApplicationModule(
        displayName = "Property",
        allowedDependencies = {"auth", "profile", "payment", "discount"})
package com.roomscanner.provider.property;
