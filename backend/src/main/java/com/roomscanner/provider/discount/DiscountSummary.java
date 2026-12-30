package com.roomscanner.provider.discount;

import java.util.UUID;

// What the room form and room list need to know about a discount package.
public record DiscountSummary(
    UUID id, 
    String name, 
    Integer percent
) {}
