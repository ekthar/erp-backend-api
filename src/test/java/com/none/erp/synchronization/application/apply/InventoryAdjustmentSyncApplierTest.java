package com.none.erp.synchronization.application.apply;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.inventory.application.MovementValidationException;
import com.none.erp.inventory.application.dto.InventoryDto;
import com.none.erp.inventory.application.service.InventoryMovementService;
import com.none.erp.synchronization.application.service.SyncTransactionProcessor;
import com.none.erp.synchronization.domain.repository.SyncTransactionRepository;
import com.none.erp.synchronization.domain.repository.SyncTransactionRepository.TransactionRow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Contract for the offline inventory-adjustment applier and its settlement path in
 * {@link SyncTransactionProcessor}. A movement rejected by an inventory domain rule
 * ({@link MovementValidationException}) is settled as PERMANENT_FAILURE — retrying it can never
 * succeed — while any other RuntimeException must escape the applier so the processor returns the
 * row to PENDING and the next sweep retries it.
 */
@ExtendWith(MockitoExtension.class)
class InventoryAdjustmentSyncApplierTest {

    private static final Long ORGANIZATION_ID = 42L;
    private static final String IDEMPOTENCY_KEY = "sync-key-1";

    @Mock private InventoryMovementService movementService;
    @Mock private SyncTransactionRepository transactionRepository;
    @Mock private SyncTransactionApplierRegistry applierRegistry;

    @Test
    void mapsPayloadToAdjustmentMovementKeyedByIdempotencyKey() {
        when(movementService.post(any(InventoryDto.CreateMovementRequest.class), eq(ORGANIZATION_ID)))
                .thenReturn(postResponse());

        SyncApplyResult result = applier().apply(ORGANIZATION_ID, IDEMPOTENCY_KEY, Map.of(
                "warehouseId", 3,
                "productId", 7,
                "productUnitId", 9,
                "quantity", -5));

        assertThat(result.status()).isEqualTo(SyncApplyResult.Status.APPLIED);
        ArgumentCaptor<InventoryDto.CreateMovementRequest> captor =
                ArgumentCaptor.forClass(InventoryDto.CreateMovementRequest.class);
        verify(movementService).post(captor.capture(), eq(ORGANIZATION_ID));
        InventoryDto.CreateMovementRequest sent = captor.getValue();
        assertThat(sent.movementType()).isEqualTo("ADJUSTMENT");
        assertThat(sent.warehouseId()).isEqualTo(3L);
        assertThat(sent.productId()).isEqualTo(7L);
        assertThat(sent.productUnitId()).isEqualTo(9L);
        assertThat(sent.quantity()).isEqualByComparingTo("-5");
        assertThat(sent.idempotencyKey()).isEqualTo(IDEMPOTENCY_KEY);
        assertThat(result.response()).containsEntry("movementId", 100L)
                .containsEntry("balanceAfter", new BigDecimal("15"));
    }

    @Test
    void malformedPayloadIsPermanentFailureAndNeverReachesTheDomain() {
        SyncApplyResult result = applier().apply(ORGANIZATION_ID, IDEMPOTENCY_KEY, Map.of("warehouseId", 3));

        assertThat(result.status()).isEqualTo(SyncApplyResult.Status.PERMANENT_FAILURE);
        assertThat(result.errorCode()).isEqualTo("MALFORMED_PAYLOAD");
        verify(movementService, never()).post(any(), anyLong());
    }

    @Test
    void movementValidationExceptionIsPermanentFailure() {
        when(movementService.post(any(InventoryDto.CreateMovementRequest.class), eq(ORGANIZATION_ID)))
                .thenThrow(new MovementValidationException("Negative stock is not allowed in warehouse 3"));

        SyncApplyResult result = applier().apply(ORGANIZATION_ID, IDEMPOTENCY_KEY, Map.of(
                "warehouseId", 3, "productId", 7, "productUnitId", 9, "quantity", -5));

        assertThat(result.status()).isEqualTo(SyncApplyResult.Status.PERMANENT_FAILURE);
        assertThat(result.errorCode()).isEqualTo("DOMAIN_REJECTED");
    }

    @Test
    void otherRuntimeExceptionsEscapeTheApplierSoTheRowStaysRetryable() {
        when(movementService.post(any(InventoryDto.CreateMovementRequest.class), eq(ORGANIZATION_ID)))
                .thenThrow(new IllegalStateException("database connection lost"));

        // The applier must NOT translate transient failures into a terminal result; letting the
        // exception escape is what sends the sync row back to PENDING for the next sweep.
        assertThatThrownBy(() -> applier().apply(ORGANIZATION_ID, IDEMPOTENCY_KEY, Map.of(
                "warehouseId", 3, "productId", 7, "productUnitId", 9, "quantity", -5)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("database connection lost");
    }

    @Test
    void processorSettlesMovementRejectionAsPermanentFailure() {
        SyncTransactionProcessor processor = processorWithApplier(new SyncTransactionApplier() {
            @Override public String transactionType() { return "INVENTORY_ADJUSTMENT"; }
            @Override public SyncApplyResult apply(Long organizationId, String idempotencyKey, java.util.Map<String, Object> payload) {
                return SyncApplyResult.permanent("DOMAIN_REJECTED");
            }
        });
        when(transactionRepository.findById(1L)).thenReturn(Optional.of(row()));

        processor.processBatch(processor);

        verify(transactionRepository).settle(eq(1L), eq("FAILED"), isNull(), eq("DOMAIN_REJECTED"), any(OffsetDateTime.class));
    }

    @Test
    void processorReturnsRowToPendingWhenApplicationThrows() {
        SyncTransactionProcessor processor = processorWithApplier(new SyncTransactionApplier() {
            @Override public String transactionType() { return "INVENTORY_ADJUSTMENT"; }
            @Override public SyncApplyResult apply(Long organizationId, String idempotencyKey, java.util.Map<String, Object> payload) {
                throw new IllegalStateException("database connection lost");
            }
        });
        when(transactionRepository.findById(1L)).thenReturn(Optional.of(row()));

        int settled = processor.processBatch(processor);

        assertThat(settled).isZero();
        // The row is returned to PENDING, not stranded in PROCESSING or marked FAILED.
        verify(transactionRepository).updateState(1L, "PENDING");
        verify(transactionRepository, never()).settle(anyLong(), anyString(), any(), any(), any(OffsetDateTime.class));
    }

    private InventoryAdjustmentSyncApplier applier() {
        return new InventoryAdjustmentSyncApplier(movementService);
    }

    private SyncTransactionProcessor processorWithApplier(SyncTransactionApplier applier) {
        lenient().when(applierRegistry.find("INVENTORY_ADJUSTMENT")).thenReturn(Optional.of(applier));
        lenient().when(transactionRepository.claimDueTransactions(anyList(), anyString(), anyInt()))
                .thenReturn(List.of(1L));
        return new SyncTransactionProcessor(transactionRepository, new ObjectMapper(), applierRegistry, 10);
    }

    private TransactionRow row() {
        return new TransactionRow(1L, ORGANIZATION_ID, 3L, 1L, "INVENTORY_ADJUSTMENT", "PENDING",
                IDEMPOTENCY_KEY, "hash", "{\"warehouseId\":3,\"productId\":7,\"productUnitId\":9,\"quantity\":-5}",
                null, null, null);
    }

    private InventoryDto.PostMovementResponse postResponse() {
        InventoryDto.MovementResponse movement = new InventoryDto.MovementResponse(
                100L, 42L, 1L, 3L, 7L, null, 9L, "ADJUSTMENT",
                new BigDecimal("-5"), BigDecimal.ZERO, "SYNC_ADJUSTMENT", 3L, null,
                OffsetDateTime.now(), IDEMPOTENCY_KEY, OffsetDateTime.now());
        InventoryDto.BalanceResponse balance = new InventoryDto.BalanceResponse(
                200L, 3L, 7L, null, 9L, new BigDecimal("15"), BigDecimal.ZERO, 1L, OffsetDateTime.now());
        return new InventoryDto.PostMovementResponse(movement, balance);
    }
}
