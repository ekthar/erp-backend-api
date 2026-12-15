package com.none.erp.shared.infrastructure.security;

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
class TokenDenylistServiceTest {

    @Mock private RedisTemplate<String, String> redis;
    @Mock private ValueOperations<String, String> valueOps;

    private TokenDenylistService service;

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(valueOps);
        service = new TokenDenylistService(redis);
    }

    @Test
    void revokeStoresTokenIdForItsRemainingLifetime() {
        service.revoke("jti-1", Duration.ofMinutes(10));
        verify(valueOps).set(eq("jwt:denylist:jti-1"), eq("1"), eq(Duration.ofMinutes(10)));
    }

    @Test
    void revokeIgnoresAlreadyExpiredOrBlankTokens() {
        service.revoke("jti-1", Duration.ZERO);
        service.revoke("jti-2", Duration.ofSeconds(-1));
        service.revoke("  ", Duration.ofMinutes(5));
        service.revoke(null, Duration.ofMinutes(5));
        verify(valueOps, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void isRevokedReflectsKeyPresence() {
        when(redis.hasKey("jwt:denylist:jti-1")).thenReturn(true);
        assertThat(service.isRevoked("jti-1")).isTrue();

        when(redis.hasKey("jwt:denylist:jti-2")).thenReturn(false);
        assertThat(service.isRevoked("jti-2")).isFalse();
        assertThat(service.isRevoked(null)).isFalse();
    }
}
