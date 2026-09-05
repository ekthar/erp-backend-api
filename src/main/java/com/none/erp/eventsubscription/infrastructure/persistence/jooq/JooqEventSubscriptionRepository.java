package com.none.erp.eventsubscription.infrastructure.persistence.jooq;

import com.none.erp.eventsubscription.domain.model.EventSubscription;
import com.none.erp.eventsubscription.domain.repository.EventSubscriptionRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqEventSubscriptionRepository implements EventSubscriptionRepository {

    private static final Table<Record> SUBSCRIPTIONS = table("event_subscriptions");

    private final DSLContext dsl;

    public JooqEventSubscriptionRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public EventSubscription create(EventSubscription subscription) {
        Record record = dsl.insertInto(SUBSCRIPTIONS)
                .set(field("organization_id", Long.class), subscription.organizationId())
                .set(field("user_id", Long.class), subscription.userId())
                .set(field("event_type", String.class), subscription.eventType())
                .set(field("channel", String.class), subscription.channel())
                .set(field("is_active", Boolean.class), subscription.active())
                .set(field("created_at", OffsetDateTime.class), subscription.createdAt())
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Subscription was not created");
        }
        return findById(subscription.organizationId(), record.get(field("id", Long.class)))
                .orElseThrow(() -> new IllegalStateException("Subscription was not reloaded"));
    }

    @Override
    public Optional<EventSubscription> findById(Long organizationId, Long id) {
        return dsl.selectFrom(SUBSCRIPTIONS)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("id", Long.class).eq(id))
                .fetchOptional(this::map);
    }

    @Override
    public List<EventSubscription> findByUser(Long organizationId, Long userId) {
        return dsl.selectFrom(SUBSCRIPTIONS)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("user_id", Long.class).eq(userId))
                .orderBy(field("id", Long.class).desc())
                .fetch(this::map);
    }

    @Override
    public List<EventSubscription> findActiveByEvent(Long organizationId, String eventType) {
        return dsl.selectFrom(SUBSCRIPTIONS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("event_type", String.class).eq(eventType))
                .and(field("is_active", Boolean.class).eq(true))
                .fetch(this::map);
    }

    @Override
    public boolean exists(Long organizationId, Long userId, String eventType, String channel) {
        return dsl.fetchExists(dsl.selectOne().from(SUBSCRIPTIONS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("user_id", Long.class).eq(userId))
                .and(field("event_type", String.class).eq(eventType))
                .and(field("channel", String.class).eq(channel)));
    }

    @Override
    public boolean delete(Long organizationId, Long id) {
        return dsl.deleteFrom(SUBSCRIPTIONS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(id))
                .execute() == 1;
    }

    private EventSubscription map(Record record) {
        return new EventSubscription(
                record.get(field("id", Long.class)),
                record.get(field("organization_id", Long.class)),
                record.get(field("user_id", Long.class)),
                record.get(field("event_type", String.class)),
                record.get(field("channel", String.class)),
                Boolean.TRUE.equals(record.get(field("is_active", Boolean.class))),
                record.get(field("created_at", OffsetDateTime.class)));
    }
}
