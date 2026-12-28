package com.roomscanner.provider.rating;

import java.time.Instant;
import java.util.List;

/** CP's figures for one provider, all branches together, exactly as CP sent them at savedAt. */
public record RatingStatistics(int reviewCount, RatingAggregate overall, SubcategoryRatings subcategories,
        List<PresetFeedback> presetFeedback, Instant savedAt) {

    /** average is null when there are no ratings. */
    public record RatingAggregate(Double average, int ratingCount) {}

    public record SubcategoryRatings(RatingAggregate service, RatingAggregate friendliness, RatingAggregate room) {}

    /**
     * percentage is out of the reviews in this option's star group (D16), because only those
     * reviewers saw the option. It is null when no review is in that group.
     */
    public record PresetFeedback(String subcategory, String optionId, String starGroup, String label,
            int count, Integer percentage) {}
}
