package com.none.erp.task.domain.model;

import java.time.OffsetDateTime;

public record NotificationTask(
        Long id,
        Long organizationId,
        String eventType,
        Long aggregateId,
        String title,
        String payload,
        Long assigneeUserId,
        String channel,
        String status,
        String notificationStatus,
        OffsetDateTime createdAt,
        OffsetDateTime completedAt) {
}
