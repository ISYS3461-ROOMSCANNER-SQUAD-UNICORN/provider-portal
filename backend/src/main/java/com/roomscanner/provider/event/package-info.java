/** event business module. Expose interfaces and DTOs here; implementations go in internal. */
@org.springframework.modulith.ApplicationModule(
        displayName = "Event",
        allowedDependencies = {"property", "profile", "rating"})
package com.roomscanner.provider.event;
