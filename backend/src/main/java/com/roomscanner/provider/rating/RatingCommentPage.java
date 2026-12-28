package com.roomscanner.provider.rating;

import java.util.List;

/** nextCursor is null on the last page. */
public record RatingCommentPage(List<RatingComment> comments, String nextCursor) {
    /** CP already masks the reviewer's name. */
    public record RatingComment(String reviewId, int overallScore, String comment, String reviewerDisplayName) {}
}
