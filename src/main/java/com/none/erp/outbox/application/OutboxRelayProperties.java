package com.none.erp.outbox.application;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Configuration for the transactional-outbox relay worker. */
@ConfigurationProperties(prefix = "erp.outbox.relay")
public record OutboxRelayProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("5000") long fixedDelayMs,
        @DefaultValue("100") int batchSize,
        @DefaultValue("8") int maxAttempts,
        @DefaultValue("300") long claimTimeoutSeconds,
        @DefaultValue("erp:outbox:events") String streamKey
) {
    public OutboxRelayProperties {
        if (fixedDelayMs <= 0) throw new IllegalArgumentException("erp.outbox.relay.fixed-delay-ms must be positive");
        if (batchSize <= 0) throw new IllegalArgumentException("erp.outbox.relay.batch-size must be positive");
        if (maxAttempts <= 0) throw new IllegalArgumentException("erp.outbox.relay.max-attempts must be positive");
        if (claimTimeoutSeconds <= 0) throw new IllegalArgumentException("erp.outbox.relay.claim-timeout-seconds must be positive");
        if (streamKey == null || streamKey.isBlank()) {
            throw new IllegalArgumentException("erp.outbox.relay.stream-key must not be blank");
        }
    }
}
