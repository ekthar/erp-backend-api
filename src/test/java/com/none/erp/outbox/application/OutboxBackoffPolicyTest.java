package com.none.erp.outbox.application;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class OutboxBackoffPolicyTest {

    private final OutboxBackoffPolicy policy = new OutboxBackoffPolicy(
            Duration.ofSeconds(30), 2.0, Duration.ofSeconds(3600));

    @Test
    void firstRetryWaitsTheBaseDelay() {
        assertThat(policy.nextDelay(0)).isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void growsExponentiallyByTheMultiplier() {
        assertThat(policy.nextDelay(1)).isEqualTo(Duration.ofSeconds(60));
        assertThat(policy.nextDelay(2)).isEqualTo(Duration.ofSeconds(120));
        assertThat(policy.nextDelay(3)).isEqualTo(Duration.ofSeconds(240));
    }

    @Test
    void isCappedAtTheConfiguredMaximum() {
        assertThat(policy.nextDelay(100)).isEqualTo(Duration.ofSeconds(3600));
        assertThat(policy.nextDelay(Integer.MAX_VALUE)).isEqualTo(Duration.ofSeconds(3600));
    }

    @Test
    void isMonotonicNonDecreasing() {
        Duration previous = Duration.ZERO;
        for (int retry = 0; retry <= 20; retry++) {
            Duration current = policy.nextDelay(retry);
            assertThat(current).isGreaterThanOrEqualTo(previous);
            previous = current;
        }
    }

    @Test
    void negativeRetryCountIsTreatedAsZero() {
        assertThat(policy.nextDelay(-5)).isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void nextAttemptAtAddsTheDelayToTheReference() {
        OffsetDateTime from = OffsetDateTime.parse("2026-08-27T10:00:00Z");
        assertThat(policy.nextAttemptAt(from, 1))
                .isEqualTo(from.plusSeconds(60));
    }

    @Test
    void derivesConfigurationFromProperties() {
        OutboxRelayProperties properties =
                new OutboxRelayProperties(true, 5000L, 100, 8, 300L, "erp:outbox:events", 10L, 3.0, 1000L);
        OutboxBackoffPolicy fromProperties = new OutboxBackoffPolicy(properties);
        assertThat(fromProperties.nextDelay(0)).isEqualTo(Duration.ofSeconds(10));
        assertThat(fromProperties.nextDelay(2)).isEqualTo(Duration.ofSeconds(90));
        assertThat(fromProperties.nextDelay(10)).isEqualTo(Duration.ofSeconds(1000));
    }
}
