package com.none.erp.communication.infrastructure.persistence.jooq;

import com.none.erp.communication.domain.model.CommunicationDeliveryAuditEntry;
import com.none.erp.communication.domain.port.CommunicationAuditRepository;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqCommunicationAuditRepository implements CommunicationAuditRepository {
    private final DSLContext dsl;

    public JooqCommunicationAuditRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public void record(CommunicationDeliveryAuditEntry entry) {
        dsl.insertInto(table("communication_delivery_audit"))
                .set(field("organization_id", Long.class), entry.organizationId())
                .set(field("channel", String.class), entry.channel().name())
                .set(field("notification_type", String.class), entry.notificationType().name())
                .set(field("recipient", String.class), entry.recipient())
                .set(field("subject", String.class), entry.subject())
                .set(field("provider_message_id", String.class), entry.providerMessageId())
                .set(field("status", String.class), entry.status().name())
                .set(field("error_code", String.class), entry.errorCode())
                .set(field("error_message", String.class), truncate(entry.errorMessage()))
                .set(field("outbox_id", Long.class), entry.outboxId())
                .set(field("occurred_at", OffsetDateTime.class), entry.occurredAt())
                .execute();
    }

    private String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 1000 ? value : value.substring(0, 1000);
    }
}
