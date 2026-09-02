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

    private static final String CLIENT_IP = "127.0.0.1";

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
        when(valueOps.increment("login:attempts:john:" + CLIENT_IP)).thenReturn(1L);

        service.recordFailure("John", CLIENT_IP); // identifiers are normalised to lowercase

        verify(redis).expire("login:attempts:john:" + CLIENT_IP, Duration.ofSeconds(900));
        verify(valueOps, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void reachingThresholdLocksAndResetsCounter() {
        when(valueOps.increment("login:attempts:john:" + CLIENT_IP)).thenReturn(5L);

        service.recordFailure("john", CLIENT_IP);

        verify(valueOps).set(eq("login:lock:john:" + CLIENT_IP), eq("1"), eq(Duration.ofSeconds(900)));
        verify(redis).delete("login:attempts:john:" + CLIENT_IP);
    }

    @Test
    void belowThresholdDoesNotLock() {
        when(valueOps.increment("login:attempts:john:" + CLIENT_IP)).thenReturn(3L);

        service.recordFailure("john", CLIENT_IP);

        verify(valueOps, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void isLockedReflectsLockKeyPresence() {
        when(redis.hasKey("login:lock:john:" + CLIENT_IP)).thenReturn(true);
        assertThat(service.isLocked("john", CLIENT_IP)).isTrue();

        when(redis.hasKey("login:lock:jane:" + CLIENT_IP)).thenReturn(false);
        assertThat(service.isLocked("jane", CLIENT_IP)).isFalse();
    }

    @Test
    void lockoutIsScopedToIdentifierAndIpPair() {
        when(redis.hasKey("login:lock:john:" + CLIENT_IP)).thenReturn(true);
        assertThat(service.isLocked("john", CLIENT_IP)).isTrue();
        // A different source address is a different pair: one attacker cannot lock a victim out.
        assertThat(service.isLocked("john", "10.0.0.2")).isFalse();
    }

    @Test
    void successClearsCounterAndLock() {
        service.recordSuccess("john", CLIENT_IP);

        verify(redis).delete("login:attempts:john:" + CLIENT_IP);
        verify(redis).delete("login:lock:john:" + CLIENT_IP);
    }

    @Test
    void blankIdentifierIsIgnored() {
        assertThat(service.isLocked("  ", CLIENT_IP)).isFalse();
        service.recordFailure(null, CLIENT_IP);
        verify(valueOps, never()).increment(any());
    }
}
