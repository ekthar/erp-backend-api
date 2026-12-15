package com.none.erp.outbox.application.service;

import com.none.erp.outbox.domain.model.OutboxEvent;

/**
 * Transport seam for publishing a claimed outbox event to the message broker.
 *
 * <p>The relay ({@link OutboxRelay}) owns claiming, backoff and dead-lettering and
 * depends only on this interface, so the delivery transport can change without
 * touching that logic. The current implementation is
 * {@link RedisStreamOutboxMessagePublisher} (Redis Streams). A future
 * {@code KafkaOutboxMessagePublisher} can be dropped in as a replacement bean with
 * no change to claim, backoff or dead-letter handling; no Kafka dependency is
 * present today.</p>
 */
public interface OutboxMessagePublisher {

    /**
     * Publishes a single event to the broker. Implementations throw a
     * {@link RuntimeException} on failure so the relay can apply backoff or
     * dead-letter the event.
     */
    void publish(OutboxEvent event);
}
