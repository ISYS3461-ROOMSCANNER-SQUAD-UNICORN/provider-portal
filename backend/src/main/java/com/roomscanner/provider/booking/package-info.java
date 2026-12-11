/** booking business module. Expose interfaces and DTOs here; implementations go in internal. */
@org.springframework.modulith.ApplicationModule(
        displayName = "Booking",
        allowedDependencies = {"property", "profile", "discount", "payment", "platform"})
package com.roomscanner.provider.booking;
