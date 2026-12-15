package com.none.erp.synchronization.infrastructure.persistence.jooq;

import com.none.erp.synchronization.domain.repository.SyncCheckpointRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSyncCheckpointRepository implements SyncCheckpointRepository {

    private final DSLContext dsl;

    public JooqSyncCheckpointRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<CheckpointRow> upsert(Long organizationId, Long deviceId, Long lastUploadedSequence) {
        Record row = dsl.insertInto(table("sync_checkpoints"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("device_id", Long.class), deviceId)
                .set(field("sync_device_id", Long.class), deviceId)
                .set(field("aggregate_type", String.class), "SYNC")
                .set(field("last_uploaded_sequence", Long.class), lastUploadedSequence)
                .set(field("last_sequence", Long.class), lastUploadedSequence)
                .set(field("last_downloaded_at"), OffsetDateTime.now())
                .onConflict(field("device_id"))
                .doUpdate()
                // Advance the checkpoint monotonically: an out-of-order or replayed request carrying a
                // lower sequence must never move the durable progress marker backwards.
                .set(field("last_uploaded_sequence", Long.class),
                        DSL.greatest(field("sync_checkpoints.last_uploaded_sequence", Long.class),
                                DSL.val(lastUploadedSequence)))
                .set(field("last_sequence", Long.class),
                        DSL.greatest(field("sync_checkpoints.last_sequence", Long.class),
                                DSL.val(lastUploadedSequence)))
                .set(field("sync_device_id", Long.class), deviceId)
                .set(field("aggregate_type", String.class), "SYNC")
                .set(field("last_downloaded_at"), OffsetDateTime.now())
                .set(field("updated_at"), OffsetDateTime.now())
                // returning() on a plain table renders no RETURNING clause (empty
                // table.fields()); the mapped columns are listed explicitly.
                .returning(field("last_uploaded_sequence", Long.class),
                        field("last_downloaded_at", OffsetDateTime.class))
                .fetchOne();
        return Optional.ofNullable(row)
                .map(r -> new CheckpointRow(r.get("last_uploaded_sequence", Long.class),
                        r.get("last_downloaded_at", OffsetDateTime.class)));
    }
}
