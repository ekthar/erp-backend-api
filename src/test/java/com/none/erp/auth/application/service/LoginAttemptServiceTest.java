package com.none.erp.auth.application.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LoginAttemptServiceTest {

    @Mock private RedisTemplate<String, String> redis;
    @Mock private ValueOperations<String, String> valueOps;

    private LoginAttemptService service;

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(valueOps);
        service = new LoginAttemptService(redis, 5, 900, 900);
    }

    @Test
    void firstFailureStartsTheWindow() {
        when(valueOps.increment("login:attempts:john")).thenReturn(1L);

        service.recordFailure("John"); // identifiers are normalised to lowercase

        verify(redis).expire("login:attempts:john", Duration.ofSeconds(900));
        verify(valueOps, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void reachingThresholdLocksAndResetsCounter() {
        when(valueOps.increment("login:attempts:john")).thenReturn(5L);

        service.recordFailure("john");

        verify(valueOps).set(eq("login:lock:john"), eq("1"), eq(Duration.ofSeconds(900)));
        verify(redis).delete("login:attempts:john");
    }

    @Test
    void belowThresholdDoesNotLock() {
        when(valueOps.increment("login:attempts:john")).thenReturn(3L);

        service.recordFailure("john");

        verify(valueOps, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void isLockedReflectsLockKeyPresence() {
        when(redis.hasKey("login:lock:john")).thenReturn(true);
        assertThat(service.isLocked("john")).isTrue();

        when(redis.hasKey("login:lock:jane")).thenReturn(false);
        assertThat(service.isLocked("jane")).isFalse();
    }

    @Test
    void successClearsCounterAndLock() {
        service.recordSuccess("john");

        verify(redis).delete("login:attempts:john");
        verify(redis).delete("login:lock:john");
    }

    @Test
    void blankIdentifierIsIgnored() {
        assertThat(service.isLocked("  ")).isFalse();
        service.recordFailure(null);
        verify(valueOps, never()).increment(any());
    }
}
