package com.none.erp.reporting.infrastructure.persistence.jooq;

import com.none.erp.reporting.domain.repository.ReportingOutboxSource;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.noCondition;
import static org.jooq.impl.DSL.table;

/**
 * jOOQ implementation of the reporting outbox source.
 *
 * <p>BOUNDARY NOTE: this is the ONLY reporting statement that touches {@code outbox_events}.
 * It reads the event TRANSPORT (event_type + payload JSON + organization_id + occurred_at) to
 * feed the projectors; it never joins or reads an operational table. This mirrors how EPIC-C
 * allowlisted the legacy dashboard read: the outbox is the event source, not a cross-module
 * operational read. The QUERY path (the /read endpoints) does NOT go through here.</p>
 */
@Repository
public class JooqReportingOutboxSource implements ReportingOutboxSource {

    private static final String T_OUTBOX = "outbox_events";

    private final DSLContext dsl;

    public JooqReportingOutboxSource(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public List<OutboxRow> fetchAfter(Long organizationId, long afterId, List<String> eventTypes, int limit) {
        return dsl.select(
                        field("id", Long.class), field("organization_id", Long.class),
                        field("aggregate_type", String.class), field("aggregate_id", Long.class),
                        field("event_type", String.class), field("payload", String.class),
                        field("occurred_at", OffsetDateTime.class))
                .from(table(T_OUTBOX))
                .where(field("id", Long.class).gt(afterId))
                .and(field("event_type", String.class).in(eventTypes))
                .and(orgScope(organizationId))
                .orderBy(field("id", Long.class).asc())
                .limit(limit)
                .fetch(r -> new OutboxRow(
                        r.get("id", Long.class), r.get("organization_id", Long.class),
                        r.get("aggregate_type", String.class), r.get("aggregate_id", Long.class),
                        r.get("event_type", String.class), r.get("payload", String.class),
                        r.get("occurred_at", OffsetDateTime.class)));
    }

    @Override
    public List<Long> organizationsWithEvents(List<String> eventTypes) {
        return dsl.selectDistinct(field("organization_id", Long.class))
                .from(table(T_OUTBOX))
                .where(field("event_type", String.class).in(eventTypes))
                .and(field("organization_id", Long.class).isNotNull())
                .orderBy(field("organization_id", Long.class).asc())
                .fetch(r -> r.get("organization_id", Long.class));
    }

    private Condition orgScope(Long organizationId) {
        return organizationId == null ? noCondition() : field("organization_id", Long.class).eq(organizationId);
    }
}
