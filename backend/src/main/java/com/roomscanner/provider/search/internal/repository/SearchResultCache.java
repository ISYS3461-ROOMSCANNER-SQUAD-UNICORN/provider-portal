package com.roomscanner.provider.search.internal.repository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Supplier;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.provider.search.SearchProvidersRequest;
import com.roomscanner.provider.search.SearchProvidersResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

/**
 * Keeps pages of search results in Redis: cache for a short time (D28). Search works without it.
 *
 * <p>Every city has a random version, and a page is stored under its city's version. Deleting the version
 * hides all of the city's pages at once. A search that was already running when the rooms changed
 * stores its page under the old version, where nobody looks.
 */
@Repository
public class SearchResultCache {
    private static final Logger log = LoggerFactory.getLogger(SearchResultCache.class);
    private static final Duration VERSION_TTL = Duration.ofHours(1);

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final Duration ttl;

    SearchResultCache(@Qualifier("cacheRedisTemplate") StringRedisTemplate redis, ObjectMapper json,
            @Value("${app.search.cache-ttl}") Duration ttl) {
        this.redis = redis;
        this.json = json;
        this.ttl = ttl;
    }

    public SearchProvidersResponse get(SearchProvidersRequest request, Supplier<SearchProvidersResponse> search) {
        if (ttl.isZero()) return search.get();
        String key;
        try {
            key = pageKey(request);
            SearchProvidersResponse saved = read(key);
            if (saved != null) return saved;
        } catch (DataAccessException redisDown) {
            log.warn("Search cache is not available, using the database: {}", redisDown.getMessage());
            return search.get();
        }
        SearchProvidersResponse found = search.get();
        try {
            redis.opsForValue().set(key, write(found), ttl);
        } catch (DataAccessException redisDown) {
            log.warn("Search result was not cached: {}", redisDown.getMessage());
        }
        return found;
    }

    public void clearCity(String country, String city) {
        try {
            redis.delete(versionKey(country, city));
        } catch (DataAccessException redisDown) {
            log.warn("Search cache was not cleared, old results can show for up to {}: {}", ttl, redisDown.getMessage());
        }
    }

    private String pageKey(SearchProvidersRequest request) {
        String versionKey = versionKey(request.country(), request.city());
        String version = redis.opsForValue().get(versionKey);
        if (version == null) {
            String fresh = UUID.randomUUID().toString();
            redis.opsForValue().setIfAbsent(versionKey, fresh, VERSION_TTL);
            version = redis.opsForValue().get(versionKey); // another copy of the backend may have been first
            if (version == null) version = fresh; // cleared again just now: nobody will find this page
        }
        return "search:page:" + version + ":" + fingerprint(request);
    }

    private static String versionKey(String country, String city) {
        return "search:version:" + country + ":" + city.toLowerCase(Locale.ROOT);
    }

    /** The same filters in another order are the same search. The city is already covered by the version. */
    private String fingerprint(SearchProvidersRequest request) {
        String filters = write(new Object[] {
                request.keyword() == null ? "" : request.keyword().strip().toLowerCase(Locale.ROOT),
                sorted(request.providerTypes()), sorted(request.roomBedTypes()), sorted(request.services()),
                request.checkIn(), request.checkOut(), request.cursor(), request.limit()});
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(filters.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static List<String> sorted(List<String> values) { return values.stream().distinct().sorted().toList(); }

    private SearchProvidersResponse read(String key) {
        String saved = redis.opsForValue().get(key);
        if (saved == null) return null;
        try {
            return json.readValue(saved, SearchProvidersResponse.class);
        } catch (JsonProcessingException oldShape) {
            return null; // written by another release: search again and replace it
        }
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
