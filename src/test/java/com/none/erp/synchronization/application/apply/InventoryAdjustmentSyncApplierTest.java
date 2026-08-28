package com.none.erp.synchronization.application.apply;

import com.none.erp.inventory.application.dto.InventoryDto;
import com.none.erp.inventory.application.service.InventoryMovementService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryAdjustmentSyncApplierTest {

    @Mock private InventoryMovementService movementService;

    @Test
    void mapsPayloadToAdjustmentMovementKeyedByIdempotencyKey() {
        InventoryAdjustmentSyncApplier applier = new InventoryAdjustmentSyncApplier(movementService);
        when(movementService.post(org.mockito.ArgumentMatchers.any())).thenReturn(postResponse());

        SyncApplyResult result = applier.apply(42L, "sync-key-1", Map.of(
                "warehouseId", 3,
                "productId", 7,
                "productUnitId", 9,
                "quantity", -5));

        assertThat(result.status()).isEqualTo(SyncApplyResult.Status.APPLIED);
        ArgumentCaptor<InventoryDto.CreateMovementRequest> captor =
                ArgumentCaptor.forClass(InventoryDto.CreateMovementRequest.class);
        verify(movementService).post(captor.capture());
        InventoryDto.CreateMovementRequest sent = captor.getValue();
        assertThat(sent.movementType()).isEqualTo("ADJUSTMENT");
        assertThat(sent.warehouseId()).isEqualTo(3L);
        assertThat(sent.productId()).isEqualTo(7L);
        assertThat(sent.productUnitId()).isEqualTo(9L);
        assertThat(sent.quantity()).isEqualByComparingTo("-5");
        assertThat(sent.idempotencyKey()).isEqualTo("sync-key-1");
    }

    @Test
    void malformedPayloadIsPermanentFailureAndNeverReachesTheDomain() {
        InventoryAdjustmentSyncApplier applier = new InventoryAdjustmentSyncApplier(movementService);

        SyncApplyResult result = applier.apply(42L, "sync-key-1", Map.of("warehouseId", 3));

        assertThat(result.status()).isEqualTo(SyncApplyResult.Status.PERMANENT_FAILURE);
        assertThat(result.errorCode()).isEqualTo("MALFORMED_PAYLOAD");
        verify(movementService, never()).post(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void domainRejectionIsPermanentFailure() {
        InventoryAdjustmentSyncApplier applier = new InventoryAdjustmentSyncApplier(movementService);
        when(movementService.post(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new IllegalStateException("negative stock not allowed"));

        SyncApplyResult result = applier.apply(42L, "sync-key-1", Map.of(
                "warehouseId", 3, "productId", 7, "productUnitId", 9, "quantity", -5));

        assertThat(result.status()).isEqualTo(SyncApplyResult.Status.PERMANENT_FAILURE);
        assertThat(result.errorCode()).isEqualTo("DOMAIN_REJECTED");
    }

    private InventoryDto.PostMovementResponse postResponse() {
        InventoryDto.MovementResponse movement = new InventoryDto.MovementResponse(
                100L, 42L, 1L, 3L, 7L, null, 9L, "ADJUSTMENT",
                new BigDecimal("-5"), BigDecimal.ZERO, "SYNC_ADJUSTMENT", 3L, null,
                OffsetDateTime.now(), "sync-key-1", OffsetDateTime.now());
        InventoryDto.BalanceResponse balance = new InventoryDto.BalanceResponse(
                200L, 3L, 7L, null, 9L, new BigDecimal("15"), BigDecimal.ZERO, 1L, OffsetDateTime.now());
        return new InventoryDto.PostMovementResponse(movement, balance);
    }
}
