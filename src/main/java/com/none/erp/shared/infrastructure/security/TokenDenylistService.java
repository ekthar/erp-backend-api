package com.none.erp.shared.infrastructure.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Revocation list for access-token ids ({@code jti}). Access tokens are stateless and short-lived,
 * so there is normally nothing to revoke; this service exists for the cases that must take effect
 * immediately — a forced logout, a compromised session, or an administrative kill. A revoked
 * {@code jti} is stored in Redis only until the token would have expired anyway, so the list stays
 * small and self-cleaning.
 */
@Service
public class TokenDenylistService {

    private static final Logger LOGGER = LoggerFactory.getLogger(TokenDenylistService.class);
    private static final String PREFIX = "jwt:denylist:";

    private final RedisTemplate<String, String> redisTemplate;

    public TokenDenylistService(RedisTemplate<String, String> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * Revokes a token id for the remaining lifetime of the token. A non-positive TTL is a token that
     * has already expired, so there is nothing to store.
     */
    public void revoke(String tokenId, Duration remainingLifetime) {
        if (tokenId == null || tokenId.isBlank() || remainingLifetime == null
                || remainingLifetime.isZero() || remainingLifetime.isNegative()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(PREFIX + tokenId, "1", remainingLifetime);
        } catch (DataAccessException redisUnavailable) {
            LOGGER.warn("Token revocation not persisted; Redis unavailable: {}", redisUnavailable.getMessage());
        }
    }

    /**
     * Returns true when the token id has been revoked. Fails <em>closed</em> is not appropriate here:
     * a Redis outage must not lock out every valid session, so an unavailable list reports not-revoked
     * and logs the degradation. The short token lifetime bounds the exposure window.
     */
    public boolean isRevoked(String tokenId) {
        if (tokenId == null || tokenId.isBlank()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(PREFIX + tokenId));
        } catch (DataAccessException redisUnavailable) {
            LOGGER.warn("Token revocation check degraded; Redis unavailable: {}", redisUnavailable.getMessage());
            return false;
        }
    }
}
