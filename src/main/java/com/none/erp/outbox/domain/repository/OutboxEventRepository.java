package com.none.erp.outbox.domain.repository;

import com.none.erp.outbox.domain.model.OutboxEvent;

import java.time.Duration;
import java.util.List;

public interface OutboxEventRepository {

    /**
     * Reclaims stale PROCESSING rows, then atomically claims up to {@code limit}
     * eligible rows using database row locks. Concurrent workers skip rows
     * already claimed by another worker.
     */
    List<OutboxEvent> claimPending(int limit, int maxAttempts, Duration claimTimeout);

    /** Marks one claimed event as published. Returns the affected-row count. */
    int markPublished(Long id);

    /** Increments retries and sets the claimed event to PENDING or FAILED. */
    int markFailed(Long id, String nextStatus);
}
