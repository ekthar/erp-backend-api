package com.none.erp.synchronization.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.support.CurrentUserContextSupport;
import com.none.erp.synchronization.application.dto.SynchronizationDto.RegisterDeviceRequest;
import com.none.erp.synchronization.application.dto.SynchronizationDto.ResolveConflictRequest;
import com.none.erp.synchronization.application.dto.SynchronizationDto.UploadTransactionRequest;
import com.none.erp.synchronization.domain.repository.SyncCheckpointRepository;
import com.none.erp.synchronization.domain.repository.SyncConflictRepository;
import com.none.erp.synchronization.domain.repository.SyncConflictRepository.ConflictRow;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * SynchronizationService talks to repository ports and uses a real ObjectMapper (constructed here
 * as a concrete instance) so JSON serialization runs for real. The repositories are mocked and the
 * terminal projections are stubbed per test.
 *
 * These tests assert the requiredOrganizationId()/MissingOrganizationContextException guard, the
 * ensureDevice active-device guard, the upload idempotency replay (existing idempotency key returns
 * without a new insert), the sequence-conflict state transition (differing request hash marks CONFLICT,
 * writes a sync_conflicts row and returns SEQUENCE_PAYLOAD_MISMATCH), the happy-path PENDING insert,
 * the registerDevice insert-vs-update branch and its null-row failure, and the status/resolve not-found
 * paths plus resolve happy path.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SynchronizationServiceTest {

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

    // ---- requiredOrganizationId guard ----

    @Test
    void registerDeviceThrowsWhenNoOrganizationContext() {
        CurrentUserContextSupport.asSuperAdmin(USER_ID);

        assertThatThrownBy(() -> service.registerDevice(new RegisterDeviceRequest("DEV-1", 1L, 2L, "1.0")))
                .isInstanceOf(MissingOrganizationContextException.class);
    }

    // ---- registerDevice ----

    @Test
    void registerDeviceInsertsWhenDeviceIsNew() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(deviceRepository.findByOrganizationIdAndDeviceCode(ORG_ID, "DEV-1")).thenReturn(Optional.empty());
        when(deviceRepository.register(eq(ORG_ID), eq("DEV-1"), nullable(Long.class), nullable(Long.class),
                eq("1.0"))).thenReturn(Optional.of(deviceRow(100L)));

        var response = service.registerDevice(new RegisterDeviceRequest("DEV-1", 1L, 2L, "1.0"));

        assertThat(response.id()).isEqualTo(100L);
        verify(deviceRepository).register(eq(ORG_ID), eq("DEV-1"), eq(1L), eq(2L), eq("1.0"));
        verify(deviceRepository, never()).reRegister(anyLong(), any(), any(), any());
    }

    @Test
    void registerDeviceUpdatesWhenDeviceAlreadyExists() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(deviceRepository.findByOrganizationIdAndDeviceCode(ORG_ID, "DEV-1"))
                .thenReturn(Optional.of(deviceRow(55L)));
        when(deviceRepository.reRegister(eq(55L), nullable(Long.class), nullable(Long.class), eq("1.0")))
                .thenReturn(Optional.of(deviceRow(55L)));

        service.registerDevice(new RegisterDeviceRequest("DEV-1", 1L, 2L, "1.0"));

        verify(deviceRepository).reRegister(55L, 1L, 2L, "1.0");
        verify(deviceRepository, never()).register(anyLong(), anyString(), any(), any(), any());
    }

    @Test
    void registerDeviceThrowsWhenPersistedRowIsNull() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(deviceRepository.findByOrganizationIdAndDeviceCode(ORG_ID, "DEV-1")).thenReturn(Optional.empty());
        when(deviceRepository.register(anyLong(), anyString(), any(), any(), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.registerDevice(new RegisterDeviceRequest("DEV-1", 1L, 2L, "1.0")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Device registration failed");
    }

    // ---- ensureDevice guard (drives upload/checkpoint/download) ----

    @Test
    void uploadThrowsWhenDeviceNotActive() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(deviceRepository.existsActive(DEVICE_ID, ORG_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.upload(uploadRequest()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Device is not active in the organization");
    }

    // ---- upload idempotency ----

    @Test
    void uploadReturnsExistingResultForKnownIdempotencyKeyWithoutInserting() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(deviceRepository.existsActive(DEVICE_ID, ORG_ID)).thenReturn(true);
        when(transactionRepository.findByOrganizationIdAndIdempotencyKey(ORG_ID, "idem-1"))
                .thenReturn(Optional.of(transactionRow(500L, "PROCESSED")));

        var response = service.upload(uploadRequest());

        assertThat(response.transactionId()).isEqualTo(500L);
        assertThat(response.state()).isEqualTo("PROCESSED");
        verify(transactionRepository, never()).insert(anyLong(), anyLong(), anyLong(), anyString(), anyString(),
                anyString(), anyString());
    }

    // ---- upload sequence conflict ----

    @Test
    void uploadMarksConflictWhenSameSequenceHasDifferentHash() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(deviceRepository.existsActive(DEVICE_ID, ORG_ID)).thenReturn(true);
        when(transactionRepository.findByOrganizationIdAndIdempotencyKey(ORG_ID, "idem-1"))
                .thenReturn(Optional.empty());
        TransactionRow sequenceRow = transactionRow(777L, "PENDING", "DIFFERENT-HASH", "{}");
        when(transactionRepository.findByDeviceAndClientSequence(ORG_ID, DEVICE_ID, 1L))
                .thenReturn(Optional.of(sequenceRow));

        var response = service.upload(uploadRequest());

        assertThat(response.state()).isEqualTo("CONFLICT");
        assertThat(response.errorCode()).isEqualTo("SEQUENCE_PAYLOAD_MISMATCH");
        assertThat(response.transactionId()).isEqualTo(777L);
        // A sync_conflicts row is inserted and the transaction is flipped to CONFLICT.
        verify(transactionRepository).updateStateAndErrorCode(777L, "CONFLICT", "SEQUENCE_PAYLOAD_MISMATCH");
        verify(conflictRepository).insertOpen(eq(ORG_ID), eq(DEVICE_ID), eq(777L), eq("SALE"),
                anyString(), eq("{}"));
    }

    @Test
    void uploadReturnsExistingWhenSameSequenceHasMatchingHash() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(deviceRepository.existsActive(DEVICE_ID, ORG_ID)).thenReturn(true);
        when(transactionRepository.findByOrganizationIdAndIdempotencyKey(ORG_ID, "idem-1"))
                .thenReturn(Optional.empty());
        String matchingHash = sha256(objectMapper_writeValueAsString(Map.of("k", "v")));
        TransactionRow sequenceRow = transactionRow(778L, "PENDING", matchingHash, "{}");
        when(transactionRepository.findByDeviceAndClientSequence(ORG_ID, DEVICE_ID, 1L))
                .thenReturn(Optional.of(sequenceRow));

        var response = service.upload(uploadRequestWithPayload(Map.of("k", "v")));

        assertThat(response.transactionId()).isEqualTo(778L);
        assertThat(response.state()).isEqualTo("PENDING");
        // No new insert and no conflict update on an idempotent replay of the same sequence.
        verify(transactionRepository, never()).insert(anyLong(), anyLong(), anyLong(), anyString(), anyString(),
                anyString(), anyString());
        verify(transactionRepository, never()).updateStateAndErrorCode(anyLong(), anyString(), anyString());
        verify(conflictRepository, never()).insertOpen(anyLong(), anyLong(), anyLong(), anyString(), anyString(),
                nullable(String.class));
    }

    // ---- upload happy path ----

    @Test
    void uploadInsertsPendingTransactionOnHappyPath() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(deviceRepository.existsActive(DEVICE_ID, ORG_ID)).thenReturn(true);
        when(transactionRepository.findByOrganizationIdAndIdempotencyKey(ORG_ID, "idem-1"))
                .thenReturn(Optional.empty());
        when(transactionRepository.findByDeviceAndClientSequence(ORG_ID, DEVICE_ID, 1L)).thenReturn(Optional.empty());
        when(transactionRepository.insert(eq(ORG_ID), eq(DEVICE_ID), eq(1L), eq("idem-1"), anyString(),
                eq("SALE"), anyString())).thenReturn(Optional.of(transactionRow(900L, "PENDING")));

        var response = service.upload(uploadRequest());

        assertThat(response.transactionId()).isEqualTo(900L);
        assertThat(response.state()).isEqualTo("PENDING");
    }

    @Test
    void uploadThrowsWhenInsertReturnsNullRow() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(deviceRepository.existsActive(DEVICE_ID, ORG_ID)).thenReturn(true);
        when(transactionRepository.findByOrganizationIdAndIdempotencyKey(ORG_ID, "idem-1"))
                .thenReturn(Optional.empty());
        when(transactionRepository.findByDeviceAndClientSequence(ORG_ID, DEVICE_ID, 1L)).thenReturn(Optional.empty());
        when(transactionRepository.insert(anyLong(), anyLong(), anyLong(), anyString(), anyString(), anyString(),
                anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.upload(uploadRequest()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("was not queued");
    }

    // ---- status ----

    @Test
    void statusThrowsWhenTransactionNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(transactionRepository.findByIdAndOrganizationId(1L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.status(1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("was not found");
    }

    @Test
    void statusRequiresOrganizationContext() {
        CurrentUserContextSupport.asSuperAdmin(USER_ID);

        assertThatThrownBy(() -> service.status(1L))
                .isInstanceOf(MissingOrganizationContextException.class);
    }

    // ---- resolve ----

    @Test
    void resolveThrowsWhenConflictNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(conflictRepository.resolve(eq(1L), eq(ORG_ID), anyString(), anyString(), nullable(Long.class),
                any(OffsetDateTime.class))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resolve(1L, new ResolveConflictRequest("accepted", Map.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("was not found");
    }

    @Test
    void resolveReturnsConflictOnHappyPath() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        ConflictRow row = new ConflictRow(321L, 5L, "SALE", null, "ACCEPTED", null, null);
        when(conflictRepository.resolve(eq(1L), eq(ORG_ID), anyString(), anyString(), nullable(Long.class),
                any(OffsetDateTime.class))).thenReturn(Optional.of(row));

        var response = service.resolve(1L, new ResolveConflictRequest("accepted", Map.of("note", "ok")));

        assertThat(response.id()).isEqualTo(321L);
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

    private String objectMapper_writeValueAsString(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sha256(String value) {
        try {
            var md = java.security.MessageDigest.getInstance("SHA-256");
            return java.util.HexFormat.of().formatHex(md.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
