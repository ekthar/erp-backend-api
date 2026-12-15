package com.none.erp.synchronization.application.apply;

import com.none.erp.inventory.application.MovementValidationException;
import com.none.erp.inventory.application.dto.InventoryDto;
import com.none.erp.inventory.application.service.InventoryMovementService;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Applies an offline inventory adjustment by posting it through the inventory module's own movement
 * service — the sync module never touches inventory tables directly. The movement is keyed on the
 * queued transaction's idempotency key so a re-presented transaction posts the ledger entry exactly
 * once, which is what makes the whole processor safe to retry.
 *
 * <p>Expected payload fields: {@code warehouseId}, {@code productId}, {@code productUnitId},
 * {@code quantity} (signed), optional {@code productBatchId} and {@code unitCost}. A malformed
 * payload is a permanent failure — retrying it would never succeed — while the movement service's
 * own transient conditions surface as retryable.
 */
@Component
public class InventoryAdjustmentSyncApplier implements SyncTransactionApplier {

    private static final String TYPE = "INVENTORY_ADJUSTMENT";

    private final InventoryMovementService inventoryMovementService;

    public InventoryAdjustmentSyncApplier(InventoryMovementService inventoryMovementService) {
        this.inventoryMovementService = inventoryMovementService;
    }

    @Override
    public String transactionType() {
        return TYPE;
    }

    @Override
    public SyncApplyResult apply(Long organizationId, String idempotencyKey, Map<String, Object> payload) {
        InventoryDto.CreateMovementRequest request;
        try {
            request = new InventoryDto.CreateMovementRequest(
                    requiredLong(payload, "warehouseId"),
                    requiredLong(payload, "productId"),
                    optionalLong(payload, "productBatchId"),
                    requiredLong(payload, "productUnitId"),
                    "ADJUSTMENT",
                    requiredDecimal(payload, "quantity"),
                    optionalDecimal(payload, "unitCost", BigDecimal.ZERO),
                    "SYNC_ADJUSTMENT",
                    requiredLong(payload, "warehouseId"),
                    null,
                    idempotencyKey);
        } catch (IllegalArgumentException malformed) {
            return SyncApplyResult.permanent("MALFORMED_PAYLOAD");
        }

        try {
            InventoryDto.PostMovementResponse response = inventoryMovementService.post(request, organizationId);
            return SyncApplyResult.applied(Map.of(
                    "movementId", response.movement().id(),
                    "balanceAfter", response.balance().quantity()));
        } catch (MovementValidationException domainRejection) {
            // A domain-rule rejection (e.g. negative stock not allowed) will never succeed on retry.
            return SyncApplyResult.permanent("DOMAIN_REJECTED");
        }
    }

    private Long requiredLong(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            return Long.parseLong(text.trim());
        }
        throw new IllegalArgumentException("Missing numeric field: " + key);
    }

    private Long optionalLong(Map<String, Object> payload, String key) {
        return payload.get(key) == null ? null : requiredLong(payload, key);
    }

    private BigDecimal requiredDecimal(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        if (value instanceof String text && !text.isBlank()) {
            return new BigDecimal(text.trim());
        }
        throw new IllegalArgumentException("Missing decimal field: " + key);
    }

    private BigDecimal optionalDecimal(Map<String, Object> payload, String key, BigDecimal fallback) {
        return payload.get(key) == null ? fallback : requiredDecimal(payload, key);
    }
}
