package com.none.erp.outbox.application.service;

import com.none.erp.outbox.application.OutboxRelayProperties;
import com.none.erp.outbox.domain.model.OutboxEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StringRecord;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.OffsetDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RedisStreamOutboxMessagePublisherTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private StreamOperations<String, Object, Object> streamOperations;

    private RedisStreamOutboxMessagePublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new RedisStreamOutboxMessagePublisher(
                redisTemplate,
                new OutboxRelayProperties(true, 5000L, 100, 8, 300L, "erp:outbox:events", 30L, 2.0, 3600L)
        );
        when(redisTemplate.opsForStream()).thenReturn(streamOperations);
        when(streamOperations.add(any(StringRecord.class))).thenReturn(RecordId.autoGenerate());
    }

    @Test
    void publishesTheFullEnvelopeAsStreamFields() {
        publisher.publish(event());

        verify(streamOperations).add(org.mockito.ArgumentMatchers.argThat(record -> {
            StringRecord stringRecord = (StringRecord) record;
            return "erp:outbox:events".equals(stringRecord.getStream())
                    && "2".equals(stringRecord.getValue().get(RedisStreamOutboxMessagePublisher.FIELD_EVENT_ID))
                    && "42".equals(stringRecord.getValue().get(RedisStreamOutboxMessagePublisher.FIELD_ORGANIZATION_ID))
                    && "SALE".equals(stringRecord.getValue().get(RedisStreamOutboxMessagePublisher.FIELD_AGGREGATE_TYPE))
                    && "90".equals(stringRecord.getValue().get(RedisStreamOutboxMessagePublisher.FIELD_AGGREGATE_ID))
                    && "SALE_COMPLETED".equals(stringRecord.getValue().get(RedisStreamOutboxMessagePublisher.FIELD_EVENT_TYPE))
                    && "1".equals(stringRecord.getValue().get(RedisStreamOutboxMessagePublisher.FIELD_EVENT_VERSION))
                    && stringRecord.getValue().get(RedisStreamOutboxMessagePublisher.FIELD_PAYLOAD) != null;
        }));
    }

    private OutboxEvent event() {
        return new OutboxEvent(
                2L, 42L, "SALE", 90L, "SALE_COMPLETED", 1,
                "{\"saleId\":90}", OffsetDateTime.parse("2026-08-27T10:00:00Z"),
                "PENDING", 0, null, null, null, null, null
        );
    }
}
