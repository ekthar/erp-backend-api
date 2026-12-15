package com.none.erp.sale.application.service;

import com.none.erp.inventory.application.dto.InventoryDto;
import com.none.erp.inventory.application.service.InventoryMovementService;
import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.sale.domain.exception.SaleExceptions;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleLine;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Single responsibility: translates sale line quantities into inventory stock movements —
 * reserving stock when a draft sale is created, releasing the reservation when a draft is
 * voided, and consuming the reservation when the sale completes. Owns the
 * reserved-quantity convention (quantity + freeQuantity, negated for consumption) and the
 * per-line cost derivation; the register-warehouse presence check is delegated to
 * {@link SaleValidationService}.
 */
@Service
public class SaleStockService {

    private final InventoryMovementService inventoryMovementService;

    public SaleStockService(InventoryMovementService inventoryMovementService) {
        this.inventoryMovementService = inventoryMovementService;
    }

    void reserveDraft(RegisterSession session, List<SaleLine> lines) {
        Long warehouseId = requireWarehouseId(session);
        for (SaleLine line : lines) {
            inventoryMovementService.reserve(warehouseId, line.getProductId(), line.getProductBatchId(),
                    line.getProductUnitId(), line.getQuantity().add(line.getFreeQuantity()));
        }
    }

    void releaseDraft(RegisterSession session, List<SaleLine> lines) {
        Long warehouseId = requireWarehouseId(session);
        for (SaleLine line : lines) {
            inventoryMovementService.releaseReservation(warehouseId, line.getProductId(), line.getProductBatchId(),
                    line.getProductUnitId(), line.getQuantity().add(line.getFreeQuantity()));
        }
    }

    void consumeReserved(Long warehouseId, Sale sale) {
        for (SaleLine line : sale.getLines()) {
            BigDecimal stockQuantity = line.getQuantity().add(line.getFreeQuantity()).negate();
            BigDecimal unitCost = line.getQuantity().signum() == 0
                    ? BigDecimal.ZERO
                    : line.getCostAmount().divide(line.getQuantity(), 6, RoundingMode.HALF_UP);
            inventoryMovementService.consumeReserved(new InventoryDto.CreateMovementRequest(
                    warehouseId,
                    line.getProductId(),
                    line.getProductBatchId(),
                    line.getProductUnitId(),
                    "SALE",
                    stockQuantity,
                    unitCost,
                    "SALE",
                    sale.getId(),
                    sale.getSoldAt(),
                    "sale:" + sale.getId() + ":line:" + line.getLineNo()
            ));
        }
    }

    private Long requireWarehouseId(RegisterSession session) {
        Long warehouseId = session.getRegister().getWarehouseId();
        if (warehouseId == null) {
            throw new SaleExceptions.Conflict("Register has no inventory warehouse configured");
        }
        return warehouseId;
    }
}
