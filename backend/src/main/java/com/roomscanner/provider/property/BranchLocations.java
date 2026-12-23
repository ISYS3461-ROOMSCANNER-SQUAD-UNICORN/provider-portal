package com.roomscanner.provider.property;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface BranchLocations {
    record Location(String city, String timeZone) {}

    Map<UUID, Location> findAll(Set<UUID> branches);
}
