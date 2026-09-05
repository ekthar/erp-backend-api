package com.none.erp.outbox.infrastructure.persistence.jooq;

import com.none.erp.outbox.domain.model.OutboxEvent;
import com.none.erp.outbox.domain.model.OutboxEventStatus;
import com.none.erp.outbox.domain.repository.OutboxEventRepository;
import org.jooq.DSLContext;
import org.jooq.JSON;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.noCondition;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqOutboxEventRepository implements OutboxEventRepository {

    private final DSLContext dsl;

    public JooqOutboxEventRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public void append(Long organizationId, String aggregateType, Long aggregateId,
                       String eventType, int eventVersion, String payload, OffsetDateTime occurredAt) {
        dsl.insertInto(table("outbox_events"))
                .set(field("organization_id"), organizationId)
                .set(field("aggregate_type"), aggregateType)
                .set(field("aggregate_id"), aggregateId)
                .set(field("event_type"), eventType)
                .set(field("event_version"), eventVersion)
                .set(field("payload", JSON.class), JSON.json(payload))
                .set(field("occurred_at"), occurredAt)
                .set(field("status"), OutboxEventStatus.PENDING.code())
                .execute();
    }

    @Override
    public List<OutboxEvent> claimPending(int limit, int maxAttempts, Duration claimTimeout) {
        OffsetDateTime now = OffsetDateTime.now();

        // Reclaim rows stuck in PROCESSING from a crashed worker before claiming.
        dsl.update(table("outbox_events"))
                .set(field("status"), OutboxEventStatus.PENDING.code())
                .set(field("claimed_at"), (OffsetDateTime) null)
                .where(field("status", String.class).eq(OutboxEventStatus.PROCESSING.code()))
                .and(field("claimed_at", OffsetDateTime.class).lt(now.minus(claimTimeout)))
                .execute();

        // Atomically claim eligible rows. The FOR UPDATE SKIP LOCKED subquery makes
        // concurrent workers skip rows another worker is claiming in the same
        // instant, so each event is picked up by exactly one worker. Eligible rows
        // are PENDING or transient FAILED whose backoff window has elapsed
        // (next_attempt_at IS NULL OR next_attempt_at <= now). DEAD_LETTER rows are
        // terminal and never claimed here.
        return dsl.update(table("outbox_events"))
                .set(field("status"), OutboxEventStatus.PROCESSING.code())
                .set(field("claimed_at"), now)
                .where(field("id", Long.class).in(
                        dsl.select(field("id", Long.class))
                                .from(table("outbox_events"))
                                .where(field("status", String.class).in(
                                        OutboxEventStatus.PENDING.code(),
                                        OutboxEventStatus.FAILED.code()))
                                .and(field("retry_count", Integer.class).lt(maxAttempts))
                                .and(field("next_attempt_at", OffsetDateTime.class).isNull()
                                        .or(field("next_attempt_at", OffsetDateTime.class).le(now)))
                                .orderBy(field("id", Long.class).asc())
                                .limit(limit)
                                .forUpdate()
                                .skipLocked()
                ))
                // A no-arg returning() expands to table.fields(), which is empty for a plain
                // (untyped) table: no RETURNING clause is rendered and fetch() would return
                // an empty list while the rows were already flipped to PROCESSING — silently
                // dropping every claimed event. The mapped columns are listed explicitly.
                .returning(
                        field("id", Long.class),
                        field("organization_id", Long.class),
                        field("aggregate_type", String.class),
                        field("aggregate_id", Long.class),
                        field("event_type", String.class),
                        field("event_version", Integer.class),
                        field("payload", JSON.class),
                        field("occurred_at", OffsetDateTime.class),
                        field("status", String.class),
                        field("retry_count", Integer.class),
                        field("published_at", OffsetDateTime.class),
                        field("claimed_at", OffsetDateTime.class),
                        field("next_attempt_at", OffsetDateTime.class),
                        field("last_error", String.class),
                        field("failed_at", OffsetDateTime.class))
                .fetch(this::mapEvent);
    }

    @Override
    public int markPublished(Long id) {
        // PROCESSING -> PUBLISHED
        requireTransition(OutboxEventStatus.PROCESSING, OutboxEventStatus.PUBLISHED);
        return dsl.update(table("outbox_events"))
                .set(field("status"), OutboxEventStatus.PUBLISHED.code())
                .set(field("published_at"), OffsetDateTime.now())
                .set(field("claimed_at"), (OffsetDateTime) null)
                .where(field("id", Long.class).eq(id))
                .and(field("status", String.class).eq(OutboxEventStatus.PROCESSING.code()))
                .execute();
    }

    @Override
    public int markRetry(Long id, OffsetDateTime nextAttemptAt, String lastError) {
        // PROCESSING -> FAILED (transient; released for a later retry cycle)
        requireTransition(OutboxEventStatus.PROCESSING, OutboxEventStatus.FAILED);
        return dsl.update(table("outbox_events"))
                .set(field("retry_count"), field("retry_count", Integer.class).add(1))
                .set(field("status"), OutboxEventStatus.FAILED.code())
                .set(field("next_attempt_at"), nextAttemptAt)
                .set(field("last_error"), lastError)
                .set(field("claimed_at"), (OffsetDateTime) null)
                .where(field("id", Long.class).eq(id))
                .and(field("status", String.class).eq(OutboxEventStatus.PROCESSING.code()))
                .execute();
    }

    @Override
    public int markDeadLetter(Long id, String lastError) {
        // PROCESSING -> DEAD_LETTER (terminal for the relay)
        requireTransition(OutboxEventStatus.PROCESSING, OutboxEventStatus.DEAD_LETTER);
        return dsl.update(table("outbox_events"))
                .set(field("retry_count"), field("retry_count", Integer.class).add(1))
                .set(field("status"), OutboxEventStatus.DEAD_LETTER.code())
                .set(field("failed_at"), OffsetDateTime.now())
                .set(field("last_error"), lastError)
                .set(field("claimed_at"), (OffsetDateTime) null)
                .where(field("id", Long.class).eq(id))
                .and(field("status", String.class).eq(OutboxEventStatus.PROCESSING.code()))
                .execute();
    }

    @Override
    public List<OutboxEvent> listDeadLettered(Long organizationId, int limit) {
        return dsl.select()
                .from(table("outbox_events"))
                .where(field("status", String.class).eq(OutboxEventStatus.DEAD_LETTER.code()))
                .and(organizationId == null
                        ? noCondition()
                        : field("organization_id", Long.class).eq(organizationId))
                .orderBy(field("failed_at", OffsetDateTime.class).desc().nullsLast(),
                        field("id", Long.class).desc())
                .limit(limit)
                .fetch(this::mapEvent);
    }

    @Override
    public int requeue(Long id, Long organizationId) {
        // DEAD_LETTER -> PENDING (administrative re-drive)
        requireTransition(OutboxEventStatus.DEAD_LETTER, OutboxEventStatus.PENDING);
        return dsl.update(table("outbox_events"))
                .set(field("status"), OutboxEventStatus.PENDING.code())
                .set(field("retry_count"), 0)
                .set(field("next_attempt_at"), (OffsetDateTime) null)
                .set(field("last_error"), (String) null)
                .set(field("failed_at"), (OffsetDateTime) null)
                .set(field("claimed_at"), (OffsetDateTime) null)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("status", String.class).eq(OutboxEventStatus.DEAD_LETTER.code()))
                .execute();
    }

    private static void requireTransition(OutboxEventStatus from, OutboxEventStatus to) {
        if (!from.canTransitionTo(to)) {
            throw new IllegalStateException(
                    "Illegal outbox status transition " + from.code() + " -> " + to.code());
        }
    }

    private OutboxEvent mapEvent(Record record) {
        return new OutboxEvent(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("aggregate_type", String.class),
                record.get("aggregate_id", Long.class),
                record.get("event_type", String.class),
                record.get("event_version", Integer.class),
                record.get("payload", String.class),
                record.get("occurred_at", OffsetDateTime.class),
                record.get("status", String.class),
                record.get("retry_count", Integer.class),
                record.get("published_at", OffsetDateTime.class),
                record.get("claimed_at", OffsetDateTime.class),
                record.get("next_attempt_at", OffsetDateTime.class),
                record.get("last_error", String.class),
                record.get("failed_at", OffsetDateTime.class)
        );
    }
}
