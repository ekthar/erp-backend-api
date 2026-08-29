package com.none.erp.outbox.application;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * Pure, side-effect-free policy that computes the exponential capped backoff used
 * to reschedule a failed outbox event. The delay for a given retry count is
 * {@code min(base * multiplier^retryCount, max)}, which is monotonic
 * non-decreasing in {@code retryCount} and never exceeds the configured maximum.
 *
 * <p>{@code retryCount} is the number of failures that have already occurred, so
 * the first retry ({@code retryCount == 0}) waits exactly {@code base}.</p>
 */
@Component
public class OutboxBackoffPolicy {

    private final Duration base;
    private final double multiplier;
    private final Duration max;

    @Autowired
    public OutboxBackoffPolicy(OutboxRelayProperties properties) {
        this(
                Duration.ofSeconds(properties.backoffBaseSeconds()),
                properties.backoffMultiplier(),
                Duration.ofSeconds(properties.backoffMaxSeconds())
        );
    }

    OutboxBackoffPolicy(Duration base, double multiplier, Duration max) {
        this.base = base;
        this.multiplier = multiplier;
        this.max = max;
    }

    /**
     * Computes the delay before the next attempt for an event that has already
     * failed {@code retryCount} times. Clamped to the configured maximum.
     */
    public Duration nextDelay(int retryCount) {
        int attempts = Math.max(retryCount, 0);
        double baseSeconds = base.getSeconds();
        double factor = Math.pow(multiplier, attempts);
        double delaySeconds = baseSeconds * factor;
        double maxSeconds = max.getSeconds();
        if (Double.isInfinite(delaySeconds) || delaySeconds >= maxSeconds) {
            return max;
        }
        return Duration.ofSeconds((long) Math.floor(delaySeconds));
    }

    /** Absolute timestamp of the next attempt, relative to {@code from}. */
    public OffsetDateTime nextAttemptAt(OffsetDateTime from, int retryCount) {
        return from.plus(nextDelay(retryCount));
    }
}
