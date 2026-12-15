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
    private static final String USER_PREFIX = "jwt:denylist:user:";
    private static final String SESSION_PREFIX = "jwt:denylist:session:";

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
     * Denylists every access token of a user for the remaining maximum lifetime of an access
     * token. Used by force logout: refresh-token rows do not record the {@code jti} of the access
     * tokens minted alongside them, so per-token revocation is impossible retroactively — a
     * subject-level key is the finest granularity the current schema supports. The TTL equals the
     * access-token lifetime so the entry self-cleans once every outstanding token has expired.
     */
    public void revokeAllForUser(Long userId, Duration remainingLifetime) {
        if (userId == null || remainingLifetime == null
                || remainingLifetime.isZero() || remainingLifetime.isNegative()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(USER_PREFIX + userId, "1", remainingLifetime);
        } catch (DataAccessException redisUnavailable) {
            LOGGER.warn("User token revocation not persisted; Redis unavailable: {}", redisUnavailable.getMessage());
        }
    }

    /**
     * Revokes every access token minted for a refresh session. Access tokens carry the
     * {@code sid} claim of the refresh session they were issued with, so revoking one
     * session (from the session-management endpoints) can denylist exactly its outstanding
     * access tokens — the finest granularity below per-token {@code jti}. The TTL equals
     * the access-token lifetime so the entry self-cleans once the tokens have expired.
     */
    public void revokeSession(Long sessionId, Duration remainingLifetime) {
        if (sessionId == null || remainingLifetime == null
                || remainingLifetime.isZero() || remainingLifetime.isNegative()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(SESSION_PREFIX + sessionId, "1", remainingLifetime);
        } catch (DataAccessException redisUnavailable) {
            LOGGER.warn("Session token revocation not persisted; Redis unavailable: {}",
                    redisUnavailable.getMessage());
        }
    }

    /**
     * Returns true when the refresh session has been revoked. Fails open like the other
     * checks: an unavailable Redis must not lock out every session, and the refresh token
     * itself is already revoked in the database.
     */
    public boolean isSessionRevoked(Long sessionId) {
        if (sessionId == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(SESSION_PREFIX + sessionId));
        } catch (DataAccessException redisUnavailable) {
            LOGGER.warn("Session token revocation check degraded; Redis unavailable: {}",
                    redisUnavailable.getMessage());
            return false;
        }
    }

    /**
     * Returns true when the subject has been denylisted (force logout). Like the per-token check,
     * a Redis outage reports not-revoked so an outage cannot lock out every session.
     */
    public boolean isUserRevoked(Long userId) {
        if (userId == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(USER_PREFIX + userId));
        } catch (DataAccessException redisUnavailable) {
            LOGGER.warn("User token revocation check degraded; Redis unavailable: {}", redisUnavailable.getMessage());
            return false;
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
