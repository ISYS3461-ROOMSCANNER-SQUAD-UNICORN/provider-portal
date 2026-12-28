package com.roomscanner.provider.rating;

/** One RATING-02 answer. overallRating is null when the provider has no reviews. */
public record RatingSummary(String providerId, Double overallRating, int reviewCount) {}
