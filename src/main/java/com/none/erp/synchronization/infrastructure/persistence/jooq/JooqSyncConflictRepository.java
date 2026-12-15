package com.none.erp.synchronization.infrastructure.persistence.jooq;

import com.none.erp.synchronization.domain.SyncConflictStatus;
import com.none.erp.synchronization.domain.repository.SyncConflictRepository;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSyncConflictRepository implements SyncConflictRepository {

    private final DSLContext dsl;

    public JooqSyncConflictRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public void insertOpen(Long organizationId, Long deviceId, Long syncTransactionId, String entityType,
                           String localPayloadJson, String serverPayloadJson) {
        dsl.insertInto(table("sync_conflicts"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("device_id", Long.class), deviceId)
                .set(field("sync_transaction_id", Long.class), syncTransactionId)
                .set(field("entity_type", String.class), entityType)
                .set(field("local_payload_json", JSONB.class),
                        localPayloadJson == null ? null : JSONB.valueOf(localPayloadJson))
                .set(field("server_payload_json", JSONB.class),
                        serverPayloadJson == null ? null : JSONB.valueOf(serverPayloadJson))
                .set(field("status", String.class), SyncConflictStatus.OPEN.code()).execute();
    }

    @Override
    public List<ConflictRow> findOpenByOrganizationId(Long organizationId) {
        return dsl.select().from(table("sync_conflicts"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("status", String.class).eq(SyncConflictStatus.OPEN.code()))
                .orderBy(field("created_at")).fetch(this::conflict);
    }

    @Override
    public Optional<ConflictRow> resolve(Long id, Long organizationId, String status, String resolutionJson,
                                         Long resolvedBy, OffsetDateTime resolvedAt) {
        Record row = dsl.update(table("sync_conflicts"))
                .set(field("status", String.class), status)
                .set(field("resolution_json", JSONB.class), JSONB.valueOf(resolutionJson))
                .set(field("resolved_at"), resolvedAt)
                .set(field("resolved_by", Long.class), resolvedBy)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                // returning() on a plain table renders no RETURNING clause (empty
                // table.fields()), so the id is returned explicitly and the row reloaded.
                .returning(field("id", Long.class)).fetchOne();
        return row == null ? Optional.empty() : findById(id, organizationId);
    }

    @Override
    public long countOpenByOrganizationId(Long organizationId) {
        return dsl.fetchCount(table("sync_conflicts"),
                field("organization_id", Long.class).eq(organizationId)
                        .and(field("status", String.class).eq(SyncConflictStatus.OPEN.code())));
    }

    private Optional<ConflictRow> findById(Long id, Long organizationId) {
        return dsl.select().from(table("sync_conflicts"))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional(this::conflict);
    }

    private ConflictRow conflict(Record row) {
        JSONB localPayload = row.get("local_payload_json", JSONB.class);
        JSONB serverPayload = row.get("server_payload_json", JSONB.class);
        return new ConflictRow(row.get("id", Long.class), row.get("sync_transaction_id", Long.class),
                row.get("entity_type", String.class), row.get("entity_id", Long.class),
                row.get("status", String.class),
                localPayload == null ? null : localPayload.data(),
                serverPayload == null ? null : serverPayload.data());
    }
}
