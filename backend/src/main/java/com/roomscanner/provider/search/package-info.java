/** search business module. Expose interfaces and DTOs here; implementations go in internal. */
@org.springframework.modulith.ApplicationModule(
        displayName = "Search",
        allowedDependencies = {"property", "profile", "discount", "booking", "platform"})
package com.roomscanner.provider.search;
