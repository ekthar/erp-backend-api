package com.none.erp.outbox.application.service;

import com.none.erp.outbox.application.OutboxRelayProperties;
import com.none.erp.outbox.domain.model.OutboxEvent;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.connection.stream.StringRecord;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * {@link OutboxMessagePublisher} that writes each event to a Redis Stream. The
 * stream envelope is a flat map of the {@code FIELD_*} constants, matching the
 * contract consumers already read. Swapping in a different transport (for example
 * Kafka) means providing a different {@link OutboxMessagePublisher} bean; the relay
 * is unaffected.
 */
@Component
public class RedisStreamOutboxMessagePublisher implements OutboxMessagePublisher {

    static final String FIELD_EVENT_ID = "eventId";
    static final String FIELD_ORGANIZATION_ID = "organizationId";
    static final String FIELD_AGGREGATE_TYPE = "aggregateType";
    static final String FIELD_AGGREGATE_ID = "aggregateId";
    static final String FIELD_EVENT_TYPE = "eventType";
    static final String FIELD_EVENT_VERSION = "eventVersion";
    static final String FIELD_PAYLOAD = "payload";
    static final String FIELD_OCCURRED_AT = "occurredAt";

    private final StringRedisTemplate redisTemplate;
    private final OutboxRelayProperties properties;

    public RedisStreamOutboxMessagePublisher(
            StringRedisTemplate redisTemplate,
            OutboxRelayProperties properties
    ) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    @Override
    public void publish(OutboxEvent event) {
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
