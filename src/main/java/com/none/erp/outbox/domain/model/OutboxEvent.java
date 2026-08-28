package com.none.erp.outbox.domain.model;

import java.time.OffsetDateTime;

/** A transactional outbox event selected for publication by the relay. */
public class OutboxEvent {

    private final Long id;
    private final Long organizationId;
    private final String aggregateType;
    private final Long aggregateId;
    private final String eventType;
    private final int eventVersion;
    private final String payload;
    private final OffsetDateTime occurredAt;
    private final String status;
    private final int retryCount;
    private final OffsetDateTime publishedAt;
    private final OffsetDateTime claimedAt;
    private final OffsetDateTime nextAttemptAt;
    private final String lastError;
    private final OffsetDateTime failedAt;

    public OutboxEvent(
            Long id,
            Long organizationId,
            String aggregateType,
            Long aggregateId,
            String eventType,
            int eventVersion,
            String payload,
            OffsetDateTime occurredAt,
            String status,
            int retryCount,
            OffsetDateTime publishedAt,
            OffsetDateTime claimedAt,
            OffsetDateTime nextAttemptAt,
            String lastError,
            OffsetDateTime failedAt
    ) {
        this.id = id;
        this.organizationId = organizationId;
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.eventVersion = eventVersion;
        this.payload = payload;
        this.occurredAt = occurredAt;
        this.status = status;
        this.retryCount = retryCount;
        this.publishedAt = publishedAt;
        this.claimedAt = claimedAt;
        this.nextAttemptAt = nextAttemptAt;
        this.lastError = lastError;
        this.failedAt = failedAt;
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getAggregateType() { return aggregateType; }
    public Long getAggregateId() { return aggregateId; }
    public String getEventType() { return eventType; }
    public int getEventVersion() { return eventVersion; }
    public String getPayload() { return payload; }
    public OffsetDateTime getOccurredAt() { return occurredAt; }
    public String getStatus() { return status; }
    public int getRetryCount() { return retryCount; }
    public OffsetDateTime getPublishedAt() { return publishedAt; }
    public OffsetDateTime getClaimedAt() { return claimedAt; }
    public OffsetDateTime getNextAttemptAt() { return nextAttemptAt; }
    public String getLastError() { return lastError; }
    public OffsetDateTime getFailedAt() { return failedAt; }
}
