package com.none.erp.licensing.infrastructure.persistence.jooq;

import com.none.erp.licensing.domain.repository.SubscriptionRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

/**
 * jOOQ implementation over the V99 {@code subscriptions} table (V558 added the status CHECK)
 * plus the shared-reference {@code organizations} read used as the tenant blocking flag.
 * Licensing owns subscriptions (module-table-ownership.properties); organizations is read-only.
 */
@Repository
public class JooqSubscriptionRepository implements SubscriptionRepository {

    private static final Table<Record> SUBSCRIPTIONS = table("subscriptions");
    private static final Table<Record> ORGANIZATIONS = table("organizations");

    private final DSLContext dsl;

    public JooqSubscriptionRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<SubscriptionSnapshot> findCurrentByOrganizationId(Long organizationId) {
        return dsl.select(
                        field("status", String.class),
                        field("trial_ends_at", OffsetDateTime.class),
                        field("end_date", OffsetDateTime.class))
                .from(SUBSCRIPTIONS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional(r -> new SubscriptionSnapshot(
                        r.get("status", String.class),
                        r.get("trial_ends_at", OffsetDateTime.class),
                        r.get("end_date", OffsetDateTime.class)));
    }

    @Override
    public boolean isOrganizationActive(Long organizationId) {
        return dsl.select(field("is_active", Boolean.class))
                .from(ORGANIZATIONS)
                .where(field("id", Long.class).eq(organizationId))
                .fetchOptional(r -> Boolean.TRUE.equals(r.get("is_active", Boolean.class)))
                .orElse(false);
    }

    @Override
    public List<SubscriptionTransition> expireLapsedTrials(OffsetDateTime now) {
        return dsl.update(SUBSCRIPTIONS)
                .set(field("status", String.class), "EXPIRED")
                .set(field("updated_at", OffsetDateTime.class), now)
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("status", String.class).eq("TRIALING"))
                .and(field("trial_ends_at", OffsetDateTime.class).lt(now))
                .returningResult(
                        field("id", Long.class),
                        field("organization_id", Long.class),
                        field("plan_id", Long.class),
                        field("status", String.class),
                        field("start_date", OffsetDateTime.class),
                        field("end_date", OffsetDateTime.class))
                .fetch(r -> new SubscriptionTransition(
                        r.get("id", Long.class),
                        r.get("organization_id", Long.class),
                        r.get("plan_id", Long.class),
                        "TRIALING",
                        r.get("status", String.class),
                        r.get("start_date", OffsetDateTime.class),
                        r.get("end_date", OffsetDateTime.class)));
    }

    @Override
    public List<SubscriptionTransition> markLapsedActivePastDue(OffsetDateTime now, int graceDays) {
        OffsetDateTime graceCutoff = now.minusDays(Math.max(0, graceDays));
        return dsl.update(SUBSCRIPTIONS)
                .set(field("status", String.class), "PAST_DUE")
                .set(field("updated_at", OffsetDateTime.class), now)
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("status", String.class).eq("ACTIVE"))
                .and(field("end_date", OffsetDateTime.class).lt(graceCutoff))
                .returningResult(
                        field("id", Long.class),
                        field("organization_id", Long.class),
                        field("plan_id", Long.class),
                        field("status", String.class),
                        field("start_date", OffsetDateTime.class),
                        field("end_date", OffsetDateTime.class))
                .fetch(r -> new SubscriptionTransition(
                        r.get("id", Long.class),
                        r.get("organization_id", Long.class),
                        r.get("plan_id", Long.class),
                        "ACTIVE",
                        r.get("status", String.class),
                        r.get("start_date", OffsetDateTime.class),
                        r.get("end_date", OffsetDateTime.class)));
    }
}
