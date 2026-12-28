package com.roomscanner.provider.rating.internal.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import com.roomscanner.provider.platform.CpClient;
import com.roomscanner.provider.platform.CpUnavailableException;
import com.roomscanner.provider.rating.RatingApi;
import com.roomscanner.provider.rating.RatingCommentPage;
import com.roomscanner.provider.rating.RatingStatistics;
import com.roomscanner.provider.rating.RatingStatistics.PresetFeedback;
import com.roomscanner.provider.rating.RatingStatistics.RatingAggregate;
import com.roomscanner.provider.rating.RatingStatistics.SubcategoryRatings;
import com.roomscanner.provider.rating.RatingSummary;
import org.springframework.stereotype.Service;

@Service
class DefaultRatingService implements RatingApi {
    private static final int COMMENTS_PER_PAGE = 10;
    private static final int MAX_PROVIDERS_PER_REQUEST = 50; // contract §5.9a

    private final CpClient cp;
    private final RatingCache cache;

    DefaultRatingService(CpClient cp, RatingCache cache) {
        this.cp = cp;
        this.cache = cache;
    }

    /** The parts of RATING-01's reply that hold the figures. */
    record StatisticsReply(int reviewCount, RatingAggregate overall, SubcategoryRatings subcategories,
            List<PresetFeedback> presetFeedback) {}

    record SummariesRequest(List<String> providerIds) {}

    record SummariesReply(List<RatingSummary> summaries) {}

    @Override
    public RatingStatistics getStatistics(String providerId) {
        String key = "rating-stats:" + providerId;
        return cache.find(key, RatingStatistics.class).orElseGet(() -> {
            var reply = cp.get("/providers/{providerId}/ratings?includeComments=false",
                    StatisticsReply.class, providerId);
            var statistics = new RatingStatistics(reply.reviewCount(), reply.overall(), reply.subcategories(),
                    reply.presetFeedback(), Instant.now());
            cache.save(key, statistics);
            return statistics;
        });
    }

    @Override
    public RatingCommentPage getComments(String providerId, String cursor) {
        String path = "/providers/{providerId}/ratings?includeSubcategories=false&includePresetFeedback=false&limit="
                + COMMENTS_PER_PAGE;
        return cursor == null
                ? cp.get(path, RatingCommentPage.class, providerId)
                : cp.get(path + "&cursor={cursor}", RatingCommentPage.class, providerId, cursor);
    }

    @Override
    public Map<String, RatingSummary> getSummaries(Collection<String> providerIds) {
        Map<String, RatingSummary> found = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();
        for (String id : new LinkedHashSet<>(providerIds)) {
            cache.find(summaryKey(id), RatingSummary.class)
                    .ifPresentOrElse(summary -> found.put(id, summary), () -> missing.add(id));
        }
        try {
            for (int from = 0; from < missing.size(); from += MAX_PROVIDERS_PER_REQUEST) {
                var ids = missing.subList(from, Math.min(from + MAX_PROVIDERS_PER_REQUEST, missing.size()));
                var reply = cp.post("/rating-summaries/batch", new SummariesRequest(ids), SummariesReply.class);
                for (RatingSummary summary : reply.summaries()) {
                    // Providers without reviews are saved too, so we don't keep asking about them.
                    cache.save(summaryKey(summary.providerId()), summary);
                    found.put(summary.providerId(), summary);
                }
            }
        } catch (CpUnavailableException cpDown) {
            // Already logged. An event answer without some ratings is better than no answer.
        }
        return found;
    }

    private static String summaryKey(String providerId) { return "rating:" + providerId; }
}
