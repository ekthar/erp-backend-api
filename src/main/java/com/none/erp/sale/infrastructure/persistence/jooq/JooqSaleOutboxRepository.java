package com.none.erp.sale.infrastructure.persistence.jooq;

import com.none.erp.outbox.domain.model.OutboxEventStatus;
import com.none.erp.sale.domain.repository.SaleOutboxRepository;
import org.jooq.DSLContext;
import org.jooq.JSON;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSaleOutboxRepository implements SaleOutboxRepository {
    private final DSLContext dsl;

    public JooqSaleOutboxRepository(DSLContext dsl) {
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
}
