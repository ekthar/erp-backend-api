package com.none.erp.shared.infrastructure.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * Read-through Redis cache for the POS product/barcode lookup path.
 * <p>
 * Cache layout:
 * <ul>
 *   <li>Version key: {@code product:lookup:ver:<orgId>} — a monotonically increasing
 *       counter bumped on every product/barcode write for that organization.</li>
 *   <li>Entry key: {@code product:lookup:<ver>:<orgId>:<barcode>} — the version is part of
 *       the entry key, so bumping the version instantly orphanizes (invalidates) every
 *       cached entry for the org without any KEYS/SCAN round (KEYS is banned). Orphanized
 *       entries expire naturally via the TTL.</li>
 * </ul>
 * <p>
 * Behavior is fail-open: any Redis serialization/connection error is logged and the
 * underlying loader is called directly, mirroring the rate limiter's fail-open posture —
 * a cache outage must never take down POS lookup. Negative results are not cached: when
 * the loader throws (e.g. barcode not found), the exception propagates to the caller.
 * <p>
 * Concurrency note: the version bump happens inside the writer's transaction but Redis is
 * not transactional with the DB; a reader that re-caches the old value between the bump
 * and the DB commit can extend staleness by at most one TTL.
 */
@Component
public class ProductLookupCache {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProductLookupCache.class);
    private static final String VERSION_KEY_PREFIX = "product:lookup:ver:";
    private static final String ENTRY_KEY_PREFIX = "product:lookup:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Duration ttl;

    public ProductLookupCache(StringRedisTemplate redisTemplate,
                              ObjectMapper objectMapper,
                              @Value("${erp.cache.product-ttl-seconds:600}") long ttlSeconds) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.ttl = Duration.ofSeconds(ttlSeconds);
    }

    /**
     * Read-through get. On a hit the cached JSON is deserialized and the loader is never
     * invoked; on a miss (or any Redis error) the loader is invoked and, when Redis is
     * reachable and the loader produced a value, the fresh value is written with the TTL.
     *
     * @param organizationId tenant scope of the lookup
     * @param barcode        the barcode being looked up (trimmed for the key)
     * @param type           the cached DTO type
     * @param loader         the underlying lookup; may throw domain not-found exceptions,
     *                       which propagate uncached
     */
    public <T> T get(Long organizationId, String barcode, Class<T> type, Supplier<T> loader) {
        String version;
        try {
            version = currentVersion(organizationId);
        } catch (RuntimeException redisFailure) {
            LOGGER.warn("Product lookup cache unavailable, failing open (organizationId={})",
                    organizationId, redisFailure);
            return loader.get();
        }

        String entryKey = entryKey(organizationId, version, barcode);
        try {
            String cached = redisTemplate.opsForValue().get(entryKey);
            if (cached != null) {
                return objectMapper.readValue(cached, type);
            }
        } catch (RuntimeException | com.fasterxml.jackson.core.JsonProcessingException readFailure) {
            LOGGER.warn("Product lookup cache read failed, falling back to loader (key={})",
                    entryKey, readFailure);
        }

        T fresh = loader.get();
        try {
            redisTemplate.opsForValue().set(entryKey, objectMapper.writeValueAsString(fresh), ttl);
        } catch (RuntimeException | com.fasterxml.jackson.core.JsonProcessingException writeFailure) {
            LOGGER.warn("Product lookup cache write failed (key={})", entryKey, writeFailure);
        }
        return fresh;
    }

    /**
     * Invalidates every cached product lookup entry for the organization by bumping the
     * per-org version counter. Must be called from every product/barcode write path for
     * that org. Redis failures are swallowed: a missed bump only extends staleness by at
     * most one TTL, which is preferable to failing a committed DB write over a cache.
     */
    public void bumpVersion(Long organizationId) {
        if (organizationId == null) {
            return;
        }
        try {
            redisTemplate.opsForValue().increment(VERSION_KEY_PREFIX + organizationId);
        } catch (RuntimeException bumpFailure) {
            LOGGER.warn("Product lookup cache version bump failed (organizationId={})",
                    organizationId, bumpFailure);
        }
    }

    /**
     * Returns the current version as a string, defaulting to {@code "0"} when the version
     * key does not exist yet (first read for an org before any write ever bumped it).
     */
    private String currentVersion(Long organizationId) {
        String version = redisTemplate.opsForValue().get(VERSION_KEY_PREFIX + organizationId);
        return version == null ? "0" : version;
    }

    private String entryKey(Long organizationId, String version, String barcode) {
        String normalizedBarcode = barcode == null ? "" : barcode.trim();
        return ENTRY_KEY_PREFIX + version + ":" + organizationId + ":" + normalizedBarcode;
    }
}
