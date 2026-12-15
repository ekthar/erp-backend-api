package com.none.erp.task.application.dto;

import java.time.OffsetDateTime;
import java.util.List;

public final class TaskDto {

    private TaskDto() {
    }

    public record TaskResponse(
            Long id,
            Long organizationId,
            String eventType,
            Long aggregateId,
            String title,
            Long assigneeUserId,
            String channel,
            String status,
            String notificationStatus,
            OffsetDateTime createdAt,
            OffsetDateTime completedAt) {
    }

    public record StatusCount(
            String status,
            long count) {
    }

    public record TaskSummaryResponse(
            long pending,
            long done,
            List<StatusCount> byStatus) {
    }
}
