package com.none.erp.synchronization.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.synchronization.application.dto.SynchronizationDto;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.Record;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import org.jooq.impl.DSL;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Service
public class SynchronizationService {
    private static final Logger LOGGER = LoggerFactory.getLogger(SynchronizationService.class);

    private final DSLContext dsl;
    private final ObjectMapper objectMapper;

    public SynchronizationService(DSLContext dsl, ObjectMapper objectMapper) {
        this.dsl = dsl;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public SynchronizationDto.DeviceResponse registerDevice(SynchronizationDto.RegisterDeviceRequest request) {
        Long organizationId = requiredOrganizationId();
        Record existing = dsl.select().from(table("sync_devices"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("device_code", String.class).eq(request.deviceCode().trim()))
                .fetchOne();
        if (existing != null) {
            Record row = null;
            try {
                row = dsl.update(table("sync_devices"))
                        .set(field("store_id", Long.class), request.storeId())
                        .set(field("register_id", Long.class), request.registerId())
                        .set(field("software_version", String.class), request.softwareVersion())
                        .set(field("device_type", String.class), "POS_TERMINAL")
                        .set(field("status", String.class), "ACTIVE")
                        .set(field("updated_at"), OffsetDateTime.now())
                        .where(field("id", Long.class).eq(existing.get("id", Long.class))).returning().fetchOne();
            } catch (Exception e) {
                LOGGER.debug("sync_devices update RETURNING failed; falling back to execute + select by id", e);
            }
            if (row == null) {
                dsl.update(table("sync_devices"))
                        .set(field("store_id", Long.class), request.storeId())
                        .set(field("register_id", Long.class), request.registerId())
                        .set(field("software_version", String.class), request.softwareVersion())
                        .set(field("device_type", String.class), "POS_TERMINAL")
                        .set(field("status", String.class), "ACTIVE")
                        .set(field("updated_at"), OffsetDateTime.now())
                        .where(field("id", Long.class).eq(existing.get("id", Long.class))).execute();
                row = dsl.select().from(table("sync_devices"))
                        .where(field("id", Long.class).eq(existing.get("id", Long.class))).fetchOne();
            }
            if (row == null) throw new IllegalStateException("Device registration failed");
            return device(row);
        }
        Record row = null;
        try {
            row = dsl.insertInto(table("sync_devices"))
                    .set(field("organization_id", Long.class), organizationId)
                    .set(field("device_code", String.class), request.deviceCode().trim())
                    .set(field("store_id", Long.class), request.storeId())
                    .set(field("register_id", Long.class), request.registerId())
                    .set(field("software_version", String.class), request.softwareVersion())
                    .set(field("device_type", String.class), "POS_TERMINAL")
                    .returning().fetchOne();
        } catch (Exception e) {
            LOGGER.debug("sync_devices insert RETURNING failed; falling back to select by device_code", e);
        }
        if (row == null) {
            row = dsl.select().from(table("sync_devices"))
                    .where(field("organization_id", Long.class).eq(organizationId))
                    .and(field("device_code", String.class).eq(request.deviceCode().trim())).fetchOne();
        }
        if (row == null) throw new IllegalStateException("Device registration failed");
        return device(row);
    }

    @Transactional
    public SynchronizationDto.UploadResponse upload(SynchronizationDto.UploadTransactionRequest request) {
        Long organizationId = requiredOrganizationId();
        ensureDevice(request.deviceId(), organizationId);
        Record existing = dsl.select().from(table("sync_transactions"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("idempotency_key", String.class).eq(request.idempotencyKey()))
                .fetchOne();
        if (existing != null) {
            return uploadResponse(existing);
        }
        String payloadJson = json(request.payload());
        String requestHash = sha256(payloadJson);
        Record sequenceExisting = dsl.select().from(table("sync_transactions"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("device_id", Long.class).eq(request.deviceId()))
                .and(field("client_sequence", Long.class).eq(request.clientSequence())).fetchOne();
        if (sequenceExisting != null) {
            if (requestHash.equals(sequenceExisting.get("request_hash", String.class))) return uploadResponse(sequenceExisting);
            dsl.update(table("sync_transactions"))
                    .set(field("state", String.class), "CONFLICT")
                    .set(field("error_code", String.class), "SEQUENCE_PAYLOAD_MISMATCH")
                    .where(field("id", Long.class).eq(sequenceExisting.get("id", Long.class))).execute();
            dsl.insertInto(table("sync_conflicts"))
                    .set(field("organization_id", Long.class), organizationId)
                    .set(field("device_id", Long.class), request.deviceId())
                    .set(field("sync_transaction_id", Long.class), sequenceExisting.get("id", Long.class))
                    .set(field("entity_type", String.class), request.transactionType().trim().toUpperCase())
                    .set(field("local_payload_json", JSONB.class), JSONB.valueOf(payloadJson))
                    .set(field("server_payload_json", JSONB.class), sequenceExisting.get("payload_json", JSONB.class))
                    .set(field("status", String.class), "OPEN").execute();
            return new SynchronizationDto.UploadResponse(sequenceExisting.get("id", Long.class), "CONFLICT", null, "SEQUENCE_PAYLOAD_MISMATCH");
        }
        Record row = null;
        try {
            row = dsl.insertInto(table("sync_transactions"))
                    .set(field("organization_id", Long.class), organizationId)
                    .set(field("device_id", Long.class), request.deviceId())
                    .set(field("client_sequence", Long.class), request.clientSequence())
                    .set(field("idempotency_key", String.class), request.idempotencyKey())
                    .set(field("request_hash", String.class), requestHash)
                    .set(field("transaction_type", String.class), request.transactionType().trim().toUpperCase())
                    .set(field("payload_json", JSONB.class), JSONB.valueOf(payloadJson))
                    .set(field("state", String.class), "PENDING")
                    .returning().fetchOne();
        } catch (Exception e) {
            LOGGER.debug("sync_transactions insert RETURNING failed; falling back to select by idempotency_key", e);
        }
        if (row == null) {
            row = dsl.select().from(table("sync_transactions"))
                    .where(field("organization_id", Long.class).eq(organizationId))
                    .and(field("idempotency_key", String.class).eq(request.idempotencyKey())).fetchOne();
        }
        if (row == null) throw new IllegalStateException("Synchronization transaction was not queued");
        return uploadResponse(row);
    }

    @Transactional
    public SynchronizationDto.CheckpointResponse checkpoint(Long deviceId, Long lastUploadedSequence) {
        Long organizationId = requiredOrganizationId();
        ensureDevice(deviceId, organizationId);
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
                .returning().fetchOne();
        return new SynchronizationDto.CheckpointResponse(deviceId, row == null ? lastUploadedSequence : row.get("last_uploaded_sequence", Long.class),
                row == null ? OffsetDateTime.now() : row.get("last_downloaded_at", OffsetDateTime.class));
    }

    @Transactional(readOnly = true)
    public SynchronizationDto.DownloadResponse download(Long deviceId, long afterSequence) {
        Long organizationId = requiredOrganizationId();
        ensureDevice(deviceId, organizationId);
        List<SynchronizationDto.TransactionStatus> transactions = dsl.select().from(table("sync_transactions"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("device_id", Long.class).eq(deviceId))
                .and(field("client_sequence", Long.class).gt(afterSequence))
                .orderBy(field("client_sequence", Long.class)).limit(500)
                .fetch(this::transactionStatus);
        long last = transactions.stream().map(SynchronizationDto.TransactionStatus::clientSequence)
                .reduce(afterSequence, Math::max);
        return new SynchronizationDto.DownloadResponse(transactions,
                new SynchronizationDto.CheckpointResponse(deviceId, last, OffsetDateTime.now()));
    }

    @Transactional(readOnly = true)
    public SynchronizationDto.TransactionStatus status(Long transactionId) {
        Long organizationId = requiredOrganizationId();
        Record row = dsl.select().from(table("sync_transactions"))
                .where(field("id", Long.class).eq(transactionId))
                .and(field("organization_id", Long.class).eq(organizationId)).fetchOne();
        if (row == null) throw new IllegalArgumentException("Synchronization transaction was not found");
        return transactionStatus(row);
    }

    @Transactional(readOnly = true)
    public List<SynchronizationDto.ConflictResponse> conflicts() {
        Long organizationId = requiredOrganizationId();
        return dsl.select().from(table("sync_conflicts"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("status", String.class).eq("OPEN"))
                .orderBy(field("created_at")).fetch(this::conflict);
    }

    @Transactional
    public SynchronizationDto.ConflictResponse resolve(Long id, SynchronizationDto.ResolveConflictRequest request) {
        Long organizationId = requiredOrganizationId();
        Record row = dsl.update(table("sync_conflicts"))
                .set(field("status", String.class), request.resolution().trim().toUpperCase())
                .set(field("resolution_json", JSONB.class), JSONB.valueOf(json(request.resolutionPayload())))
                .set(field("resolved_at"), OffsetDateTime.now())
                .set(field("resolved_by", Long.class), CurrentUserContext.getCurrentUserId().orElse(null))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .returning().fetchOne();
        if (row == null) throw new IllegalArgumentException("Synchronization conflict was not found");
        return conflict(row);
    }

    @Transactional(readOnly = true)
    public SynchronizationDto.SyncHealthResponse health() {
        Long organizationId = requiredOrganizationId();
        long activeDevices = dsl.fetchCount(table("sync_devices"),
                field("organization_id", Long.class).eq(organizationId)
                        .and(field("status", String.class).eq("ACTIVE")));
        long openConflicts = dsl.fetchCount(table("sync_conflicts"),
                field("organization_id", Long.class).eq(organizationId)
                        .and(field("status", String.class).eq("OPEN")));
        OffsetDateTime oldestPendingAt = dsl.select(field("created_at", OffsetDateTime.class))
                .from(table("sync_transactions"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("state", String.class).eq("PENDING"))
                .orderBy(field("created_at").asc())
                .limit(1)
                .fetchOne(field("created_at", OffsetDateTime.class));
        return new SynchronizationDto.SyncHealthResponse(
                activeDevices,
                countByState(organizationId, "PENDING"),
                countByState(organizationId, "PROCESSING"),
                countByState(organizationId, "APPLIED"),
                countByState(organizationId, "FAILED"),
                openConflicts,
                oldestPendingAt);
    }

    private long countByState(Long organizationId, String state) {
        return dsl.fetchCount(table("sync_transactions"),
                field("organization_id", Long.class).eq(organizationId)
                        .and(field("state", String.class).eq(state)));
    }

    private void ensureDevice(Long deviceId, Long organizationId) {
        if (!dsl.fetchExists(selectOne().from(table("sync_devices"))
                .where(field("id", Long.class).eq(deviceId))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("status", String.class).eq("ACTIVE")))) {
            throw new IllegalArgumentException("Device is not active in the organization");
        }
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new);
    }

    private SynchronizationDto.DeviceResponse device(Record row) {
        return new SynchronizationDto.DeviceResponse(row.get("id", Long.class), row.get("organization_id", Long.class),
                row.get("device_code", String.class), row.get("store_id", Long.class), row.get("register_id", Long.class),
                row.get("software_version", String.class), row.get("status", String.class), row.get("last_sync_at", OffsetDateTime.class));
    }

    private SynchronizationDto.TransactionStatus transactionStatus(Record row) {
        return new SynchronizationDto.TransactionStatus(row.get("id", Long.class), row.get("device_id", Long.class),
                row.get("client_sequence", Long.class), row.get("transaction_type", String.class), row.get("state", String.class),
                map(row.get("response_json", JSONB.class)), row.get("error_code", String.class), row.get("processed_at", OffsetDateTime.class));
    }

    private SynchronizationDto.UploadResponse uploadResponse(Record row) {
        return new SynchronizationDto.UploadResponse(row.get("id", Long.class), row.get("state", String.class),
                map(row.get("response_json", JSONB.class)), row.get("error_code", String.class));
    }

    private SynchronizationDto.ConflictResponse conflict(Record row) {
        return new SynchronizationDto.ConflictResponse(row.get("id", Long.class), row.get("sync_transaction_id", Long.class),
                row.get("entity_type", String.class), row.get("entity_id", Long.class), row.get("status", String.class),
                map(row.get("local_payload_json", JSONB.class)), map(row.get("server_payload_json", JSONB.class)));
    }

    private String json(Object value) {
        try { return objectMapper.writeValueAsString(value == null ? Map.of() : value); }
        catch (JsonProcessingException e) { throw new IllegalArgumentException("Synchronization payload is not serializable", e); }
    }
    private Map<String, Object> map(JSONB json) {
        if (json == null) return null;
        try { return objectMapper.readValue(json.data(), new TypeReference<>() { }); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Stored synchronization payload is invalid", e); }
    }
    private String sha256(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
