package com.roomscanner.provider.rating.internal.service;

import java.time.Duration;
import java.util.Optional;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** CP's answers for 10 minutes (D13, D28). Without Redis we simply ask CP every time. */
@Component
class RatingCache {
    static final Duration LIFETIME = Duration.ofMinutes(10);
    private static final Logger log = LoggerFactory.getLogger(RatingCache.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    RatingCache(StringRedisTemplate cacheRedisTemplate, ObjectMapper json) {
        this.redis = cacheRedisTemplate;
        this.json = json;
    }

    <T> Optional<T> find(String key, Class<T> type) {
        try {
            String saved = redis.opsForValue().get(key);
            return saved == null ? Optional.empty() : Optional.of(json.readValue(saved, type));
        } catch (DataAccessException | JsonProcessingException failure) {
            log.warn("Could not read {} from the cache: {}", key, failure.getMessage());
            return Optional.empty();
        }
    }

    void save(String key, Object value) {
        try {
            redis.opsForValue().set(key, json.writeValueAsString(value), LIFETIME);
        } catch (DataAccessException | JsonProcessingException failure) {
            log.warn("Could not save {} in the cache: {}", key, failure.getMessage());
        }
    }
}
