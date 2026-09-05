package com.none.erp.eventsubscription.domain.model;

import java.time.OffsetDateTime;

public record EventSubscription(
        Long id,
        Long organizationId,
        Long userId,
        String eventType,
        String channel,
        boolean active,
        OffsetDateTime createdAt) {
}
