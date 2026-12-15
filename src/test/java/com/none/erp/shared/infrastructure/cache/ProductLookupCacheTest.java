package com.none.erp.shared.infrastructure.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Mockito tests for the read-through POS product-lookup cache: hit path, miss-then-cache
 * path, version-bump invalidation, and Redis failure passthrough (fail-open). The real
 * Redis round-trip is NOT exercised here — integration coverage needs Testcontainers and
 * is out of scope for this unit layer.
 */
@ExtendWith(MockitoExtension.class)
class ProductLookupCacheTest {

    private static final Long ORG = 42L;
    private static final String VERSION_KEY = "product:lookup:ver:42";
    private static final Duration TTL = Duration.ofSeconds(600);

    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOps;

    private ProductLookupCache cache;

    @BeforeEach
    void setUp() {
        cache = new ProductLookupCache(redisTemplate, new ObjectMapper(), 600);
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOps);
    }

    private record Payload(Long productId, String name) {}

    @Test
    void hitReturnsCachedJsonWithoutCallingLoader() {
        when(valueOps.get(VERSION_KEY)).thenReturn("0");
        when(valueOps.get("product:lookup:0:42:BC-1"))
                .thenReturn("{\"productId\":30,\"name\":\" widget \"}");

        AtomicInteger loaderCalls = new AtomicInteger();
        Payload result = cache.get(ORG, "BC-1", Payload.class, () -> {
            loaderCalls.incrementAndGet();
            return new Payload(30L, "widget");
        });

        assertThat(result.productId()).isEqualTo(30L);
        assertThat(loaderCalls.get()).isZero();
        verify(valueOps, never()).set(anyString(), anyString(), eq(TTL));
    }

    @Test
    void missCallsLoaderThenCachesResultUnderVersionedKey() {
        // Missing version key defaults to "0" (first read for the org, no bump yet).
        when(valueOps.get(VERSION_KEY)).thenReturn(null);
        when(valueOps.get("product:lookup:0:42:BC-1")).thenReturn(null);

        Payload result = cache.get(ORG, " BC-1 ", Payload.class, () -> new Payload(30L, "widget"));

        assertThat(result.productId()).isEqualTo(30L);
        verify(valueOps).set("product:lookup:0:42:BC-1", "{\"productId\":30,\"name\":\"widget\"}", TTL);
    }

    @Test
    void versionBumpOrphansCachedEntriesAndIncrementUsesVersionKey() {
        when(valueOps.get(VERSION_KEY)).thenReturn("0", "1");
        when(valueOps.get("product:lookup:0:42:BC-1")).thenReturn("{\"productId\":30,\"name\":\"widget\"}");
        when(valueOps.get("product:lookup:1:42:BC-1")).thenReturn(null);

        AtomicInteger loaderCalls = new AtomicInteger();
        cache.get(ORG, "BC-1", Payload.class, countingLoader(loaderCalls));
        // Simulates the post-write state: bumpVersion moved the org version 0 -> 1, so the
        // same barcode now resolves to a different entry key and must miss.
        cache.bumpVersion(ORG);
        cache.get(ORG, "BC-1", Payload.class, countingLoader(loaderCalls));

        assertThat(loaderCalls.get()).isEqualTo(1);
        verify(valueOps).increment(VERSION_KEY);
        // On the post-bump miss the loader's fresh payload is re-cached under the new key.
        verify(valueOps).set("product:lookup:1:42:BC-1", "{\"productId\":77,\"name\":\"fresh\"}", TTL);
    }

    @Test
    void redisFailureOnReadFailsOpenToLoaderWithoutCaching() {
        when(valueOps.get(anyString())).thenThrow(new IllegalStateException("redis down"));

        AtomicInteger loaderCalls = new AtomicInteger();
        Payload result = cache.get(ORG, "BC-1", Payload.class, countingLoader(loaderCalls));

        assertThat(result.productId()).isEqualTo(77L);
        assertThat(loaderCalls.get()).isEqualTo(1);
        verify(valueOps, never()).set(anyString(), anyString(), eq(TTL));
    }

    @Test
    void bumpVersionSwallowsRedisFailure() {
        when(valueOps.increment(VERSION_KEY)).thenThrow(new IllegalStateException("redis down"));

        assertThatCode(() -> cache.bumpVersion(ORG)).doesNotThrowAnyException();
    }

    @Test
    void loaderExceptionPropagatesUncached() {
        when(valueOps.get(VERSION_KEY)).thenReturn("0");
        when(valueOps.get("product:lookup:0:42:BC-1")).thenReturn(null);

        assertThatCode(() -> cache.get(ORG, "BC-1", Payload.class, () -> {
            throw new IllegalArgumentException("barcode not found");
        })).isInstanceOf(IllegalArgumentException.class);
        verify(valueOps, never()).set(anyString(), anyString(), eq(TTL));
    }

    private java.util.function.Supplier<Payload> countingLoader(AtomicInteger counter) {
        return () -> {
            counter.incrementAndGet();
            return new Payload(77L, "fresh");
        };
    }
}
