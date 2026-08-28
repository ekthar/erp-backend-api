package com.none.erp.outbox.application.dto;

import java.time.OffsetDateTime;

/** Response payloads for the outbox administration endpoints. */
public final class OutboxDto {

    private OutboxDto() {
    }

    /** One dead-lettered outbox event, for inspection before re-driving. */
    public record DeadLetterResponse(
            Long id,
            Long organizationId,
            String aggregateType,
            Long aggregateId,
            String eventType,
            int eventVersion,
            int retryCount,
            String lastError,
            OffsetDateTime occurredAt,
            OffsetDateTime failedAt
    ) {
    }

    /** Result of a re-drive request. */
    public record RequeueResponse(Long id, String status) {
    }
}
