package com.none.erp.auth.application.service;

import com.none.erp.shared.application.service.SystemConfigService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Bounds password-guessing on the login endpoint. Failed attempts are counted per identifier and
 * client IP pair in Redis with a sliding window; once the threshold is reached that pair is locked
 * for a cooldown period and further attempts are rejected before the password is ever checked. A
 * successful login clears the counter. Keying on both identifier AND client IP means an attacker
 * cannot lock arbitrary users out of their accounts from a different source address, while still
 * throttling guessing attempts from the attacker's own address.
 *
 * <p>Redis is the right home for this state: the counters and the lock are inherently short-lived,
 * expire on their own, and are shared across application instances without a schema change. The
 * service fails <em>open</em> if Redis is unavailable — a login outage must not become a total
 * authentication outage — while logging the degradation so it is visible to operators.
 */
@Service
public class LoginAttemptService {

    private static final Logger LOGGER = LoggerFactory.getLogger(LoginAttemptService.class);
    private static final String ATTEMPTS_PREFIX = "login:attempts:";
    private static final String LOCK_PREFIX = "login:lock:";

    private final RedisTemplate<String, String> redisTemplate;
    private final int maxAttempts;
    private final Duration attemptWindow;
    private final Duration lockDuration;
    private SystemConfigService systemConfigService;

    public LoginAttemptService(
            RedisTemplate<String, String> redisTemplate,
            @Value("${security.login.max-attempts:5}") int maxAttempts,
            @Value("${security.login.attempt-window-seconds:900}") long attemptWindowSeconds,
            @Value("${security.login.lock-seconds:900}") long lockSeconds) {
        this.redisTemplate = redisTemplate;
        this.maxAttempts = maxAttempts;
        this.attemptWindow = Duration.ofSeconds(attemptWindowSeconds);
        this.lockDuration = Duration.ofSeconds(lockSeconds);
    }

    /**
     * Database override for the file-based tunables (item 54). Optional so direct
     * constructions in tests keep working with the configured defaults.
     */
    @Autowired(required = false)
    public void setSystemConfigService(SystemConfigService systemConfigService) {
        this.systemConfigService = systemConfigService;
    }

    private int effectiveMaxAttempts() {
        return systemConfigService == null
                ? maxAttempts
                : systemConfigService.getInt("auth.login.max-attempts", maxAttempts);
    }

    private Duration effectiveAttemptWindow() {
        if (systemConfigService == null) {
            return attemptWindow;
        }
        return Duration.ofSeconds(
                systemConfigService.getLong("auth.login.attempt-window-seconds", attemptWindow.getSeconds()));
    }

    private Duration effectiveLockDuration() {
        if (systemConfigService == null) {
            return lockDuration;
        }
        return Duration.ofSeconds(
                systemConfigService.getLong("auth.login.lock-seconds", lockDuration.getSeconds()));
    }

    /**
     * Returns true when the identifier and client IP pair is currently locked out. Callers should
     * treat a locked pair exactly like invalid credentials so a lockout does not confirm the
     * account exists.
     */
    public boolean isLocked(String identifier, String clientIp) {
        String key = attemptKey(identifier, clientIp);
        if (key == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(LOCK_PREFIX + key));
        } catch (DataAccessException redisUnavailable) {
            LOGGER.warn("Login lockout check degraded; Redis unavailable: {}", redisUnavailable.getMessage());
            return false;
        }
    }

    /**
     * Records a failed authentication for the identifier and client IP pair. When the count reaches
     * the configured threshold that pair is locked for the cooldown period and the counter is reset.
     */
    public void recordFailure(String identifier, String clientIp) {
        String key = attemptKey(identifier, clientIp);
        if (key == null) {
            return;
        }
        try {
            String attemptsKey = ATTEMPTS_PREFIX + key;
            Long attempts = redisTemplate.opsForValue().increment(attemptsKey);
            if (attempts != null && attempts == 1L) {
                // First failure in this window starts the window clock.
                redisTemplate.expire(attemptsKey, effectiveAttemptWindow());
            }
            int threshold = effectiveMaxAttempts();
            if (attempts != null && attempts >= threshold) {
                redisTemplate.opsForValue().set(LOCK_PREFIX + key, "1", effectiveLockDuration());
                redisTemplate.delete(attemptsKey);
                LOGGER.warn("Login temporarily locked after {} failed attempts for identifier hash {}",
                        threshold, key.hashCode());
            }
        } catch (DataAccessException redisUnavailable) {
            LOGGER.warn("Login failure not recorded; Redis unavailable: {}", redisUnavailable.getMessage());
        }
    }

    /** Clears the failure counter and any lock after a successful authentication. */
    public void recordSuccess(String identifier, String clientIp) {
        String key = attemptKey(identifier, clientIp);
        if (key == null) {
            return;
        }
        try {
            redisTemplate.delete(ATTEMPTS_PREFIX + key);
            redisTemplate.delete(LOCK_PREFIX + key);
        } catch (DataAccessException redisUnavailable) {
            LOGGER.warn("Login counter not cleared; Redis unavailable: {}", redisUnavailable.getMessage());
        }
    }

    private String attemptKey(String identifier, String clientIp) {
        String normalizedIdentifier = normalize(identifier);
        if (normalizedIdentifier == null) {
            return null;
        }
        return normalizedIdentifier + ":" + normalizeIp(clientIp);
    }

    private String normalizeIp(String clientIp) {
        if (clientIp == null || clientIp.isBlank()) {
            return "unknown";
        }
        return clientIp.trim().toLowerCase();
    }

    private String normalize(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return null;
        }
        return identifier.trim().toLowerCase();
    }
}
