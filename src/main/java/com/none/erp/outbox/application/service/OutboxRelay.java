package com.none.erp.outbox.application.service;

import com.none.erp.outbox.application.OutboxRelayProperties;
import com.none.erp.outbox.domain.model.OutboxEvent;
import com.none.erp.outbox.domain.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.connection.stream.StringRecord;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Relay worker for the transactional outbox. Periodically picks unpublished
 * events from {@code outbox_events} and publishes each one to a Redis Stream,
 * marking it {@code PUBLISHED} on success. Failed attempts increment the
 * retry counter; once {@code maxAttempts} is exhausted the event is marked
 * {@code FAILED} (terminal, for manual replay/inspection).
 *
 * <p>Delivery is at-least-once: if the relay crashes between the Redis write
 * and the status update, the event is published again on the next cycle.
 * Consumers must therefore deduplicate using the {@code eventId} stream field.</p>
 *
 * <p>Rows are claimed as {@code PROCESSING} with {@code FOR UPDATE SKIP LOCKED}
 * before publishing, so multiple application instances running the relay never
 * publish the same event concurrently. Claims are released on success/failure
 * and stale claims (crashed worker) are recovered after the claim timeout.</p>
 */
@Component
public class OutboxRelay {

    static final String FIELD_EVENT_ID = "eventId";
    static final String FIELD_ORGANIZATION_ID = "organizationId";
    static final String FIELD_AGGREGATE_TYPE = "aggregateType";
    static final String FIELD_AGGREGATE_ID = "aggregateId";
    static final String FIELD_EVENT_TYPE = "eventType";
    static final String FIELD_EVENT_VERSION = "eventVersion";
    static final String FIELD_PAYLOAD = "payload";
    static final String FIELD_OCCURRED_AT = "occurredAt";

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository outboxEventRepository;
    private final StringRedisTemplate redisTemplate;
    private final OutboxRelayProperties properties;

    public OutboxRelay(
            OutboxEventRepository outboxEventRepository,
            StringRedisTemplate redisTemplate,
            OutboxRelayProperties properties
    ) {
        this.outboxEventRepository = outboxEventRepository;
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${erp.outbox.relay.fixed-delay-ms:5000}")
    public void relayPendingEvents() {
        if (!properties.enabled()) {
            return;
        }
        try {
            List<OutboxEvent> events = outboxEventRepository.claimPending(
                    properties.batchSize(),
                    properties.maxAttempts(),
                    Duration.ofSeconds(properties.claimTimeoutSeconds())
            );
            for (OutboxEvent event : events) {
                relayOne(event);
            }
        } catch (RuntimeException exception) {
            // Never let a relay cycle kill the scheduler; the next cycle retries.
            log.error("Outbox relay cycle failed; will retry on the next cycle", exception);
        }
    }

    private void relayOne(OutboxEvent event) {
        try {
            publish(event);
            outboxEventRepository.markPublished(event.getId());
        } catch (RuntimeException exception) {
            String nextStatus = event.getRetryCount() + 1 >= properties.maxAttempts()
                    ? "FAILED"
                    : "PENDING";
            outboxEventRepository.markFailed(event.getId(), nextStatus);
            if ("FAILED".equals(nextStatus)) {
                log.error(
                        "Outbox event {} ({}) marked FAILED after {} attempts",
                        event.getId(),
                        event.getEventType(),
                        properties.maxAttempts(),
                        exception
                );
            } else {
                log.warn(
                        "Outbox event {} ({}) publication attempt {} failed; will retry",
                        event.getId(),
                        event.getEventType(),
                        event.getRetryCount() + 1,
                        exception
                );
            }
        }
    }

    private void publish(OutboxEvent event) {
        Map<String, String> fields = new HashMap<>();
        fields.put(FIELD_EVENT_ID, String.valueOf(event.getId()));
        fields.put(FIELD_ORGANIZATION_ID, String.valueOf(event.getOrganizationId()));
        fields.put(FIELD_AGGREGATE_TYPE, event.getAggregateType());
        fields.put(FIELD_AGGREGATE_ID, String.valueOf(event.getAggregateId()));
        fields.put(FIELD_EVENT_TYPE, event.getEventType());
        fields.put(FIELD_EVENT_VERSION, String.valueOf(event.getEventVersion()));
        fields.put(FIELD_PAYLOAD, event.getPayload());
        fields.put(FIELD_OCCURRED_AT, event.getOccurredAt().toString());

        StringRecord record = StreamRecords.newRecord()
                .in(properties.streamKey())
                .ofStrings(fields);
        redisTemplate.opsForStream().add(record);
    }
}
