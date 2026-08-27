package com.none.erp.outbox.infrastructure.persistence.jooq;

import com.none.erp.outbox.domain.model.OutboxEvent;
import com.none.erp.outbox.domain.repository.OutboxEventRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqOutboxEventRepository implements OutboxEventRepository {

    private final DSLContext dsl;

    public JooqOutboxEventRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public List<OutboxEvent> claimPending(int limit, int maxAttempts, Duration claimTimeout) {
        OffsetDateTime now = OffsetDateTime.now();

        // Reclaim rows stuck in PROCESSING from a crashed worker before claiming.
        dsl.update(table("outbox_events"))
                .set(field("status"), "PENDING")
                .set(field("claimed_at"), (OffsetDateTime) null)
                .where(field("status", String.class).eq("PROCESSING"))
                .and(field("claimed_at", OffsetDateTime.class).lt(now.minus(claimTimeout)))
                .execute();

        // Atomically claim eligible rows. The FOR UPDATE SKIP LOCKED subquery
        // makes concurrent workers skip rows another worker is claiming in the
        // same instant, so each event is picked up by exactly one worker.
        return dsl.update(table("outbox_events"))
                .set(field("status"), "PROCESSING")
                .set(field("claimed_at"), now)
                .where(field("id", Long.class).in(
                        dsl.select(field("id", Long.class))
                                .from(table("outbox_events"))
                                .where(field("status", String.class).eq("PENDING"))
                                .and(field("retry_count", Integer.class).lt(maxAttempts))
                                .orderBy(field("id", Long.class).asc())
                                .limit(limit)
                                .forUpdate()
                                .skipLocked()
                ))
                .returning()
                .fetch(this::mapEvent);
    }

    @Override
    public int markPublished(Long id) {
        return dsl.update(table("outbox_events"))
                .set(field("status"), "PUBLISHED")
                .set(field("published_at"), OffsetDateTime.now())
                .set(field("claimed_at"), (OffsetDateTime) null)
                .where(field("id", Long.class).eq(id))
                .and(field("status", String.class).eq("PROCESSING"))
                .execute();
    }

    @Override
    public int markFailed(Long id, String nextStatus) {
        return dsl.update(table("outbox_events"))
                .set(field("retry_count"), field("retry_count", Integer.class).add(1))
                .set(field("status"), nextStatus)
                .set(field("claimed_at"), (OffsetDateTime) null)
                .where(field("id", Long.class).eq(id))
                .and(field("status", String.class).eq("PROCESSING"))
                .execute();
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
                record.get("claimed_at", OffsetDateTime.class)
        );
    }
}
