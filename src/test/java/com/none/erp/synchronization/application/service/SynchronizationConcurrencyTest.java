package com.none.erp.synchronization.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.support.CurrentUserContextSupport;
import com.none.erp.synchronization.application.dto.SynchronizationDto.RegisterDeviceRequest;
import com.none.erp.synchronization.application.dto.SynchronizationDto.UploadTransactionRequest;
import com.none.erp.synchronization.domain.repository.SyncCheckpointRepository;
import com.none.erp.synchronization.domain.repository.SyncCheckpointRepository.CheckpointRow;
import com.none.erp.synchronization.domain.repository.SyncConflictRepository;
import com.none.erp.synchronization.domain.repository.SyncDeviceRepository;
import com.none.erp.synchronization.domain.repository.SyncDeviceRepository.DeviceRow;
import com.none.erp.synchronization.domain.repository.SyncTransactionRepository;
import com.none.erp.synchronization.domain.repository.SyncTransactionRepository.TransactionRow;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Focused concurrency/idempotency guard tests for the synchronization mainline. Where
 * {@link SynchronizationServiceTest} exercises the branch behaviour, this class asserts the
 * single-effect guarantees that protect against duplicate/parallel client submissions:
 * <ul>
 *   <li>upload replay on a known idempotency key returns the canonical persisted response and takes
 *       NO insert path (verify insert is never invoked);</li>
 *   <li>a same device+client_sequence replay with an identical request hash is idempotent (returns the
 *       existing row, no insert, no conflict transition);</li>
 *   <li>a mismatched hash produces exactly ONE CONFLICT transition and exactly ONE sync_conflicts insert;</li>
 *   <li>checkpoint upsert (onConflict device_id doUpdate) converges to a single canonical
 *       last_uploaded_sequence for repeated calls rather than duplicating rows;</li>
 *   <li>registerDevice re-registration is idempotent: it updates and returns the existing device rather
 *       than inserting a duplicate.</li>
 * </ul>
 *
 * OPTIMISTIC-LOCK / VERSION NOTE: the synchronization module (like the other EPIC-H target modules) has
 * NO expectedVersion-based repository.update(entity, expectedVersion) path on mainline. Idempotency here
 * is enforced by the idempotency_key / (device_id, client_sequence) uniqueness plus the checkpoint upsert,
 * not by a row version column. There is therefore no optimistic-lock version-conflict code path to assert
 * for this module; that concern is owned by the enum/version work in EPIC-B/E on their branches. These
 * tests instead prove the idempotency guards that DO exist on mainline, now through repository mocks.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SynchronizationConcurrencyTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;
    private static final Long DEVICE_ID = 9L;

    @Mock private SyncDeviceRepository deviceRepository;
    @Mock private SyncCheckpointRepository checkpointRepository;
    @Mock private SyncTransactionRepository transactionRepository;
    @Mock private SyncConflictRepository conflictRepository;

    private ObjectMapper objectMapper;
    private SynchronizationService service;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        service = new SynchronizationService(deviceRepository, checkpointRepository, transactionRepository,
                conflictRepository, objectMapper);
    }

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    // ---- upload idempotency: duplicate idempotency key ----

    @Test
    void duplicateIdempotencyKeyReturnsCanonicalResponseWithoutSecondInsert() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(deviceRepository.existsActive(DEVICE_ID, ORG_ID)).thenReturn(true);
        when(transactionRepository.findByOrganizationIdAndIdempotencyKey(ORG_ID, "idem-1"))
                .thenReturn(Optional.of(transactionRow(500L, "PENDING")));

        var response = service.upload(uploadRequest());

        assertThat(response.transactionId()).isEqualTo(500L);
        assertThat(response.state()).isEqualTo("PENDING");
        verify(transactionRepository, never()).insert(anyLong(), anyLong(), anyLong(), anyString(), anyString(),
                anyString(), anyString());
        verify(transactionRepository, never()).updateState(anyLong(), anyString());
        verify(transactionRepository, never()).updateStateAndErrorCode(anyLong(), anyString(), anyString());
    }

    // ---- upload idempotency: same-sequence replay with matching hash ----

    @Test
    void sameSequenceReplayWithMatchingHashIsIdempotent() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(deviceRepository.existsActive(DEVICE_ID, ORG_ID)).thenReturn(true);
        when(transactionRepository.findByOrganizationIdAndIdempotencyKey(ORG_ID, "idem-1"))
                .thenReturn(Optional.empty());
        String matchingHash = sha256(writeJson(Map.of("k", "v")));
        when(transactionRepository.findByDeviceAndClientSequence(ORG_ID, DEVICE_ID, 1L))
                .thenReturn(Optional.of(transactionRow(600L, "PENDING", matchingHash, "{}")));

        var response = service.upload(uploadRequestWithPayload(Map.of("k", "v")));

        assertThat(response.transactionId()).isEqualTo(600L);
        assertThat(response.state()).isEqualTo("PENDING");
        verify(transactionRepository, never()).insert(anyLong(), anyLong(), anyLong(), anyString(), anyString(),
                anyString(), anyString());
        verify(transactionRepository, never()).updateStateAndErrorCode(anyLong(), anyString(), anyString());
        verify(conflictRepository, never()).insertOpen(anyLong(), anyLong(), anyLong(), anyString(), anyString(),
                nullable(String.class));
    }

    // ---- upload idempotency: same-sequence replay with mismatched hash -> single conflict effect ----

    @Test
    void sameSequenceReplayWithMismatchedHashProducesExactlyOneConflictEffect() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(deviceRepository.existsActive(DEVICE_ID, ORG_ID)).thenReturn(true);
        when(transactionRepository.findByOrganizationIdAndIdempotencyKey(ORG_ID, "idem-1"))
                .thenReturn(Optional.empty());
        when(transactionRepository.findByDeviceAndClientSequence(ORG_ID, DEVICE_ID, 1L))
                .thenReturn(Optional.of(transactionRow(777L, "PENDING", "STALE-HASH", "{}")));

        var response = service.upload(uploadRequest());

        assertThat(response.transactionId()).isEqualTo(777L);
        assertThat(response.state()).isEqualTo("CONFLICT");
        assertThat(response.errorCode()).isEqualTo("SEQUENCE_PAYLOAD_MISMATCH");
        verify(transactionRepository, times(1)).updateStateAndErrorCode(777L, "CONFLICT", "SEQUENCE_PAYLOAD_MISMATCH");
        verify(conflictRepository, times(1)).insertOpen(eq(ORG_ID), eq(DEVICE_ID), eq(777L), anyString(),
                anyString(), nullable(String.class));
    }

    // ---- checkpoint upsert convergence ----

    @Test
    void repeatedCheckpointsConvergeToSingleCanonicalSequence() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(deviceRepository.existsActive(DEVICE_ID, ORG_ID)).thenReturn(true);
        when(checkpointRepository.upsert(ORG_ID, DEVICE_ID, 50L))
                .thenReturn(Optional.of(new CheckpointRow(50L, OffsetDateTime.now())));

        var first = service.checkpoint(DEVICE_ID, 50L);
        var second = service.checkpoint(DEVICE_ID, 50L);

        assertThat(first.lastUploadedSequence()).isEqualTo(50L);
        assertThat(second.lastUploadedSequence()).isEqualTo(50L);
        assertThat(second.lastUploadedSequence()).isEqualTo(first.lastUploadedSequence());
        assertThat(first.deviceId()).isEqualTo(DEVICE_ID);
        verify(checkpointRepository, times(2)).upsert(ORG_ID, DEVICE_ID, 50L);
    }

    // ---- idempotent create: device re-registration ----

    @Test
    void deviceReRegistrationUpdatesExistingDeviceWithoutInsertingDuplicate() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(deviceRepository.findByOrganizationIdAndDeviceCode(ORG_ID, "DEV-1"))
                .thenReturn(Optional.of(deviceRow(55L)));
        when(deviceRepository.reRegister(eq(55L), nullable(Long.class), nullable(Long.class), eq("1.0")))
                .thenReturn(Optional.of(deviceRow(55L)));

        var response = service.registerDevice(new RegisterDeviceRequest("DEV-1", 1L, 2L, "1.0"));

        assertThat(response.id()).isEqualTo(55L);
        verify(deviceRepository, never()).register(anyLong(), anyString(), any(), any(), any());
        verify(deviceRepository).reRegister(55L, 1L, 2L, "1.0");
    }

    // ---- helpers ----

    private UploadTransactionRequest uploadRequest() {
        return uploadRequestWithPayload(Map.of("amount", 10));
    }

    private UploadTransactionRequest uploadRequestWithPayload(Map<String, Object> payload) {
        return new UploadTransactionRequest(DEVICE_ID, 1L, "idem-1", "SALE", payload);
    }

    private DeviceRow deviceRow(Long id) {
        return new DeviceRow(id, ORG_ID, "DEV-1", 1L, 2L, "1.0", "ACTIVE", null);
    }

    private TransactionRow transactionRow(Long id, String state) {
        return transactionRow(id, state, null, null);
    }

    private TransactionRow transactionRow(Long id, String state, String requestHash, String payloadJson) {
        return new TransactionRow(id, ORG_ID, DEVICE_ID, 1L, "SALE", state, "idem-1", requestHash, payloadJson,
                null, null, null);
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sha256(String value) {
        try {
            var md = java.security.MessageDigest.getInstance("SHA-256");
            return java.util.HexFormat.of().formatHex(
                    md.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
