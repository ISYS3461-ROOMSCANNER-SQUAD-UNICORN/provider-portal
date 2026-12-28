package com.roomscanner.provider.rating;

import java.util.Collection;
import java.util.Map;

/** Ratings owned and calculated by CP. We only show them, never recalculate them (PP-RATING-S01). */
public interface RatingApi {
    /** RATING-01 figures, kept for 10 minutes. */
    RatingStatistics getStatistics(String providerId);

    /** One page of RATING-01 comments, always fresh from CP. Pass null for the first page. */
    RatingCommentPage getComments(String providerId, String cursor);

    /**
     * RATING-02 for many providers, by provider ID, each kept for 10 minutes. When CP is down, the
     * providers we have no answer for are left out, so the caller can rank them last.
     */
    Map<String, RatingSummary> getSummaries(Collection<String> providerIds);
}
