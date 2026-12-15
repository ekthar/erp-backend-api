package com.none.erp.synchronization.infrastructure.persistence.jooq;

import com.none.erp.synchronization.domain.SyncTransactionState;
import com.none.erp.synchronization.domain.repository.SyncTransactionRepository;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.Record;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSyncTransactionRepository implements SyncTransactionRepository {

    private static final Logger LOGGER = LoggerFactory.getLogger(JooqSyncTransactionRepository.class);

    private final DSLContext dsl;

    public JooqSyncTransactionRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<TransactionRow> findById(Long transactionId) {
        return Optional.ofNullable(dsl.select().from(table("sync_transactions"))
                .where(field("id", Long.class).eq(transactionId))
                .fetchOne())
                .map(this::transaction);
    }

    @Override
    public Optional<TransactionRow> findByIdAndOrganizationId(Long transactionId, Long organizationId) {
        return Optional.ofNullable(dsl.select().from(table("sync_transactions"))
                .where(field("id", Long.class).eq(transactionId))
                .and(field("organization_id", Long.class).eq(organizationId)).fetchOne())
                .map(this::transaction);
    }

    @Override
    public Optional<TransactionRow> findByOrganizationIdAndIdempotencyKey(Long organizationId, String idempotencyKey) {
        return Optional.ofNullable(dsl.select().from(table("sync_transactions"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("idempotency_key", String.class).eq(idempotencyKey))
                .fetchOne())
                .map(this::transaction);
    }

    @Override
    public Optional<TransactionRow> findByDeviceAndClientSequence(Long organizationId, Long deviceId,
                                                                  Long clientSequence) {
        return Optional.ofNullable(dsl.select().from(table("sync_transactions"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("device_id", Long.class).eq(deviceId))
                .and(field("client_sequence", Long.class).eq(clientSequence)).fetchOne())
                .map(this::transaction);
    }

    @Override
    public List<TransactionRow> findByDeviceAfterSequence(Long organizationId, Long deviceId,
                                                          long afterSequence, int limit) {
        return dsl.select().from(table("sync_transactions"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("device_id", Long.class).eq(deviceId))
                .and(field("client_sequence", Long.class).gt(afterSequence))
                .orderBy(field("client_sequence", Long.class)).limit(limit)
                .fetch(this::transaction);
    }

    @Override
    public Optional<TransactionRow> insert(Long organizationId, Long deviceId, Long clientSequence,
                                           String idempotencyKey, String requestHash, String transactionType,
                                           String payloadJson) {
        Record row = null;
        try {
            // returning() on a plain table renders no RETURNING clause (empty table.fields());
            // return the generated id and reload the row (fallback below still guards).
            Record idRow = dsl.insertInto(table("sync_transactions"))
                    .set(field("organization_id", Long.class), organizationId)
                    .set(field("device_id", Long.class), deviceId)
                    .set(field("client_sequence", Long.class), clientSequence)
                    .set(field("idempotency_key", String.class), idempotencyKey)
                    .set(field("request_hash", String.class), requestHash)
                    .set(field("transaction_type", String.class), transactionType)
                    .set(field("payload_json", JSONB.class), JSONB.valueOf(payloadJson))
                    .set(field("state", String.class), SyncTransactionState.PENDING.name())
                    .returning(field("id", Long.class)).fetchOne();
            if (idRow != null) {
                row = dsl.select().from(table("sync_transactions"))
                        .where(field("id", Long.class).eq(idRow.get(field("id", Long.class))))
                        .fetchOne();
            }
        } catch (Exception e) {
            LOGGER.debug("sync_transactions insert RETURNING failed; falling back to select by idempotency_key", e);
        }
        if (row == null) {
            row = dsl.select().from(table("sync_transactions"))
                    .where(field("organization_id", Long.class).eq(organizationId))
                    .and(field("idempotency_key", String.class).eq(idempotencyKey)).fetchOne();
        }
        return Optional.ofNullable(row).map(this::transaction);
    }

    @Override
    public void updateState(Long transactionId, String state) {
        dsl.update(table("sync_transactions"))
                .set(field("state", String.class), state)
                .where(field("id", Long.class).eq(transactionId))
                .execute();
    }

    @Override
    public void updateStateAndErrorCode(Long transactionId, String state, String errorCode) {
        dsl.update(table("sync_transactions"))
                .set(field("state", String.class), state)
                .set(field("error_code", String.class), errorCode)
                .where(field("id", Long.class).eq(transactionId))
                .execute();
    }

    @Override
    public void settle(Long transactionId, String state, String responseJson, String errorCode,
                       OffsetDateTime processedAt) {
        dsl.update(table("sync_transactions"))
                .set(field("state", String.class), state)
                .set(field("response_json", JSONB.class), responseJson == null ? null : JSONB.valueOf(responseJson))
                .set(field("error_code", String.class), errorCode)
                .set(field("processed_at"), processedAt)
                .where(field("id", Long.class).eq(transactionId))
                .execute();
    }

    @Override
    public List<Long> claimDueTransactions(List<String> claimableStates, String processingState, int limit) {
        List<Long> ids = dsl.select(field("id", Long.class))
                .from(table("sync_transactions"))
                .where(field("state", String.class).in(claimableStates))
                .orderBy(field("created_at"))
                .limit(limit)
                .forUpdate().skipLocked()
                .fetch(field("id", Long.class));
        if (!ids.isEmpty()) {
            dsl.update(table("sync_transactions"))
                    .set(field("state", String.class), processingState)
                    .where(field("id", Long.class).in(ids))
                    .execute();
        }
        return ids;
    }

    @Override
    public OffsetDateTime findOldestCreatedAtByState(Long organizationId, String state) {
        return dsl.select(field("created_at", OffsetDateTime.class))
                .from(table("sync_transactions"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("state", String.class).eq(state))
                .orderBy(field("created_at").asc())
                .limit(1)
                .fetchOne(field("created_at", OffsetDateTime.class));
    }

    @Override
    public long countByOrganizationIdAndState(Long organizationId, String state) {
        return dsl.fetchCount(table("sync_transactions"),
                field("organization_id", Long.class).eq(organizationId)
                        .and(field("state", String.class).eq(state)));
    }

    private TransactionRow transaction(Record row) {
        JSONB payload = row.get("payload_json", JSONB.class);
        JSONB response = row.get("response_json", JSONB.class);
        return new TransactionRow(row.get("id", Long.class), row.get("organization_id", Long.class),
                row.get("device_id", Long.class), row.get("client_sequence", Long.class),
                row.get("transaction_type", String.class), row.get("state", String.class),
                row.get("idempotency_key", String.class), row.get("request_hash", String.class),
                payload == null ? null : payload.data(),
                response == null ? null : response.data(), row.get("error_code", String.class),
                row.get("processed_at", OffsetDateTime.class));
    }
}
