package com.none.erp.outbox.domain.repository;

import com.none.erp.outbox.domain.model.OutboxEvent;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

public interface OutboxEventRepository {

    /**
     * Appends a new event to the outbox in the caller's transaction. The row is
     * inserted with status {@code PENDING} and is immediately eligible for the
     * relay (no next-attempt delay).
     */
    void append(Long organizationId, String aggregateType, Long aggregateId,
                String eventType, int eventVersion, String payload, OffsetDateTime occurredAt);

    /**
     * Reclaims stale PROCESSING rows, then atomically claims up to {@code limit}
     * eligible rows using database row locks. Eligible rows are {@code PENDING} or
     * transient {@code FAILED} rows whose {@code next_attempt_at} has elapsed
     * (NULL or {@code <= now}) and whose {@code retry_count} is below
     * {@code maxAttempts}. Concurrent workers skip rows already claimed by another
     * worker. {@code DEAD_LETTER} rows are never claimed.
     */
    List<OutboxEvent> claimPending(int limit, int maxAttempts, Duration claimTimeout);

    /** Marks one claimed event as published. Returns the affected-row count. */
    int markPublished(Long id);

    /**
     * Records a transient failure: increments {@code retry_count}, sets status to
     * {@code FAILED}, stores the next attempt time and last error, and releases the
     * claim so a later cycle can retry once the backoff window elapses.
     */
    int markRetry(Long id, OffsetDateTime nextAttemptAt, String lastError);

    /**
     * Moves an event to the terminal {@code DEAD_LETTER} state: increments
     * {@code retry_count}, stamps {@code failed_at}, stores the last error, and
     * releases the claim. Dead-lettered events are only revived by an explicit
     * administrative re-drive.
     */
    int markDeadLetter(Long id, String lastError);

    /** Lists dead-lettered events for a tenant, newest first, capped at {@code limit}. */
    List<OutboxEvent> listDeadLettered(Long organizationId, int limit);

    /**
     * Administrative re-drive: transitions a tenant's {@code DEAD_LETTER} event back
     * to {@code PENDING}, resetting {@code retry_count} and clearing the backoff,
     * error and claim bookkeeping. Returns the affected-row count.
     */
    int requeue(Long id, Long organizationId);
}
