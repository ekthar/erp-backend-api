package com.none.erp.synchronization.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.synchronization.application.dto.SynchronizationDto;
import com.none.erp.synchronization.domain.SyncTransactionState;
import com.none.erp.synchronization.domain.repository.SyncCheckpointRepository;
import com.none.erp.synchronization.domain.repository.SyncCheckpointRepository.CheckpointRow;
import com.none.erp.synchronization.domain.repository.SyncConflictRepository;
import com.none.erp.synchronization.domain.repository.SyncConflictRepository.ConflictRow;
import com.none.erp.synchronization.domain.repository.SyncDeviceRepository;
import com.none.erp.synchronization.domain.repository.SyncDeviceRepository.DeviceRow;
import com.none.erp.synchronization.domain.repository.SyncTransactionRepository;
import com.none.erp.synchronization.domain.repository.SyncTransactionRepository.TransactionRow;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

@Service
public class SynchronizationService {

    private final SyncDeviceRepository deviceRepository;
    private final SyncCheckpointRepository checkpointRepository;
    private final SyncTransactionRepository transactionRepository;
    private final SyncConflictRepository conflictRepository;
    private final ObjectMapper objectMapper;

    public SynchronizationService(SyncDeviceRepository deviceRepository,
                                  SyncCheckpointRepository checkpointRepository,
                                  SyncTransactionRepository transactionRepository,
                                  SyncConflictRepository conflictRepository,
                                  ObjectMapper objectMapper) {
        this.deviceRepository = deviceRepository;
        this.checkpointRepository = checkpointRepository;
        this.transactionRepository = transactionRepository;
        this.conflictRepository = conflictRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public SynchronizationDto.DeviceResponse registerDevice(SynchronizationDto.RegisterDeviceRequest request) {
        Long organizationId = requiredOrganizationId();
        String deviceCode = request.deviceCode().trim();
        DeviceRow existing = deviceRepository.findByOrganizationIdAndDeviceCode(organizationId, deviceCode)
                .orElse(null);
        if (existing != null) {
            DeviceRow row = deviceRepository.reRegister(existing.id(), request.storeId(), request.registerId(),
                            request.softwareVersion())
                    .orElseThrow(() -> new IllegalStateException("Device registration failed"));
            return device(row);
        }
        DeviceRow row = deviceRepository.register(organizationId, deviceCode, request.storeId(),
                        request.registerId(), request.softwareVersion())
                .orElseThrow(() -> new IllegalStateException("Device registration failed"));
        return device(row);
    }

    @Transactional
    public SynchronizationDto.UploadResponse upload(SynchronizationDto.UploadTransactionRequest request) {
        Long organizationId = requiredOrganizationId();
        ensureDevice(request.deviceId(), organizationId);
        TransactionRow existing = transactionRepository
                .findByOrganizationIdAndIdempotencyKey(organizationId, request.idempotencyKey())
                .orElse(null);
        if (existing != null) {
            return uploadResponse(existing);
        }
        String payloadJson = json(request.payload());
        String requestHash = sha256(payloadJson);
        TransactionRow sequenceExisting = transactionRepository
                .findByDeviceAndClientSequence(organizationId, request.deviceId(), request.clientSequence())
                .orElse(null);
        if (sequenceExisting != null) {
            if (requestHash.equals(sequenceExisting.requestHash())) return uploadResponse(sequenceExisting);
            transactionRepository.updateStateAndErrorCode(sequenceExisting.id(),
                    SyncTransactionState.CONFLICT.name(), "SEQUENCE_PAYLOAD_MISMATCH");
            conflictRepository.insertOpen(organizationId, request.deviceId(), sequenceExisting.id(),
                    request.transactionType().trim().toUpperCase(), payloadJson, sequenceExisting.payloadJson());
            return new SynchronizationDto.UploadResponse(sequenceExisting.id(),
                    SyncTransactionState.CONFLICT.name(), null, "SEQUENCE_PAYLOAD_MISMATCH");
        }
        TransactionRow row = transactionRepository.insert(organizationId, request.deviceId(), request.clientSequence(),
                        request.idempotencyKey(), requestHash, request.transactionType().trim().toUpperCase(), payloadJson)
                .orElseThrow(() -> new IllegalStateException("Synchronization transaction was not queued"));
        return uploadResponse(row);
    }

    @Transactional
    public SynchronizationDto.CheckpointResponse checkpoint(Long deviceId, Long lastUploadedSequence) {
        Long organizationId = requiredOrganizationId();
        ensureDevice(deviceId, organizationId);
        CheckpointRow row = checkpointRepository.upsert(organizationId, deviceId, lastUploadedSequence).orElse(null);
        return new SynchronizationDto.CheckpointResponse(deviceId,
                row == null ? lastUploadedSequence : row.lastUploadedSequence(),
                row == null ? OffsetDateTime.now() : row.lastDownloadedAt());
    }

    @Transactional(readOnly = true)
    public SynchronizationDto.DownloadResponse download(Long deviceId, long afterSequence) {
        Long organizationId = requiredOrganizationId();
        ensureDevice(deviceId, organizationId);
        List<SynchronizationDto.TransactionStatus> transactions = transactionRepository
                .findByDeviceAfterSequence(organizationId, deviceId, afterSequence, 500).stream()
                .map(this::transactionStatus)
                .toList();
        long last = transactions.stream().map(SynchronizationDto.TransactionStatus::clientSequence)
                .reduce(afterSequence, Math::max);
        return new SynchronizationDto.DownloadResponse(transactions,
                new SynchronizationDto.CheckpointResponse(deviceId, last, OffsetDateTime.now()));
    }

    @Transactional(readOnly = true)
    public SynchronizationDto.TransactionStatus status(Long transactionId) {
        Long organizationId = requiredOrganizationId();
        TransactionRow row = transactionRepository.findByIdAndOrganizationId(transactionId, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Synchronization transaction was not found"));
        return transactionStatus(row);
    }

    @Transactional(readOnly = true)
    public List<SynchronizationDto.ConflictResponse> conflicts() {
        Long organizationId = requiredOrganizationId();
        return conflictRepository.findOpenByOrganizationId(organizationId).stream()
                .map(this::conflict)
                .toList();
    }

    @Transactional
    public SynchronizationDto.ConflictResponse resolve(Long id, SynchronizationDto.ResolveConflictRequest request) {
        Long organizationId = requiredOrganizationId();
        ConflictRow row = conflictRepository.resolve(id, organizationId,
                        request.resolution().trim().toUpperCase(), json(request.resolutionPayload()),
                        CurrentUserContext.getCurrentUserId().orElse(null), OffsetDateTime.now())
                .orElseThrow(() -> new IllegalArgumentException("Synchronization conflict was not found"));
        return conflict(row);
    }

    @Transactional(readOnly = true)
    public SynchronizationDto.SyncHealthResponse health() {
        Long organizationId = requiredOrganizationId();
        long activeDevices = deviceRepository.countActiveByOrganizationId(organizationId);
        long openConflicts = conflictRepository.countOpenByOrganizationId(organizationId);
        OffsetDateTime oldestPendingAt = transactionRepository
                .findOldestCreatedAtByState(organizationId, SyncTransactionState.PENDING.name());
        return new SynchronizationDto.SyncHealthResponse(
                activeDevices,
                transactionRepository.countByOrganizationIdAndState(organizationId, SyncTransactionState.PENDING.name()),
                transactionRepository.countByOrganizationIdAndState(organizationId, SyncTransactionState.PROCESSING.name()),
                transactionRepository.countByOrganizationIdAndState(organizationId, SyncTransactionState.APPLIED.name()),
                transactionRepository.countByOrganizationIdAndState(organizationId, SyncTransactionState.FAILED.name()),
                openConflicts,
                oldestPendingAt);
    }

    private void ensureDevice(Long deviceId, Long organizationId) {
        if (!deviceRepository.existsActive(deviceId, organizationId)) {
            throw new IllegalArgumentException("Device is not active in the organization");
        }
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new);
    }

    private SynchronizationDto.DeviceResponse device(DeviceRow row) {
        return new SynchronizationDto.DeviceResponse(row.id(), row.organizationId(), row.deviceCode(),
                row.storeId(), row.registerId(), row.softwareVersion(), row.status(), row.lastSyncAt());
    }

    private SynchronizationDto.TransactionStatus transactionStatus(TransactionRow row) {
        return new SynchronizationDto.TransactionStatus(row.id(), row.deviceId(), row.clientSequence(),
                row.transactionType(), row.state(), map(row.responseJson()), row.errorCode(), row.processedAt());
    }

    private SynchronizationDto.UploadResponse uploadResponse(TransactionRow row) {
        return new SynchronizationDto.UploadResponse(row.id(), row.state(), map(row.responseJson()), row.errorCode());
    }

    private SynchronizationDto.ConflictResponse conflict(ConflictRow row) {
        return new SynchronizationDto.ConflictResponse(row.id(), row.syncTransactionId(), row.entityType(),
                row.entityId(), row.status(), map(row.localPayloadJson()), map(row.serverPayloadJson()));
    }

    private String json(Object value) {
        try { return objectMapper.writeValueAsString(value == null ? Map.of() : value); }
        catch (JsonProcessingException e) { throw new IllegalArgumentException("Synchronization payload is not serializable", e); }
    }

    private Map<String, Object> map(String json) {
        if (json == null) return null;
        try { return objectMapper.readValue(json, new TypeReference<>() { }); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Stored synchronization payload is invalid", e); }
    }

    private String sha256(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
