package com.none.erp.synchronization.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public final class SynchronizationDto {
    private SynchronizationDto() { }

    public record RegisterDeviceRequest(@NotBlank @Size(max = 100) String deviceCode,
                                        Long storeId, Long registerId,
                                        @Size(max = 50) String softwareVersion) { }
    public record DeviceResponse(Long id, Long organizationId, String deviceCode, Long storeId,
                                 Long registerId, String softwareVersion, String status,
                                 OffsetDateTime lastSyncAt) { }

    public record UploadTransactionRequest(@NotNull Long deviceId, @NotNull Long clientSequence,
                                           @NotBlank @Size(max = 160) String idempotencyKey,
                                           @NotBlank @Size(max = 50) String transactionType,
                                           @NotNull Map<String, Object> payload) { }
    public record UploadResponse(Long transactionId, String state, Map<String, Object> response,
                                 String errorCode) { }
    public record TransactionStatus(Long transactionId, Long deviceId, Long clientSequence,
                                    String transactionType, String state, Map<String, Object> response,
                                    String errorCode, OffsetDateTime processedAt) { }
    public record DownloadResponse(List<TransactionStatus> transactions, CheckpointResponse checkpoint) { }
    public record UploadBatchRequest(@NotNull Long deviceId,
                                     @NotNull List<UploadTransactionRequest> transactions) { }
    public record CheckpointResponse(Long deviceId, long lastUploadedSequence,
                                     OffsetDateTime lastDownloadedAt) { }
    public record ResolveConflictRequest(@NotBlank String resolution,
                                         Map<String, Object> resolutionPayload) { }
    public record ConflictResponse(Long id, Long transactionId, String entityType,
                                   Long entityId, String status, Map<String, Object> localPayload,
                                   Map<String, Object> serverPayload) { }

    public record SyncHealthResponse(long activeDevices,
                                     long pending,
                                     long processing,
                                     long applied,
                                     long failed,
                                     long openConflicts,
                                     OffsetDateTime oldestPendingAt) { }
}
