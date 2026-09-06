package com.none.erp.sale.application.service;

import com.none.erp.sale.application.dto.SaleDto;
import com.none.erp.sale.domain.model.Sale;

import java.util.List;

/**
 * Maps the sale aggregate (with lines) to its API response representation. Shared by
 * {@link SaleService} (draft/get/list/recalculate paths) and
 * {@link SaleCompletionService} (completion paths) so both expose identical payloads.
 */
final class SaleResponseMapper {

    private SaleResponseMapper() {
    }

    static SaleDto.SaleResponse toResponse(Sale sale) {
        List<SaleDto.SaleLineResponse> lines = sale.getLines().stream().map(line -> new SaleDto.SaleLineResponse(
                line.getId(), line.getLineNo(), line.getProductId(), line.getProductVariantId(),
                line.getProductBatchId(), line.getProductUnitId(), line.getBarcode(), line.getQuantity(),
                line.getFreeQuantity(), line.getUnitPrice(), line.getGrossAmount(), line.getDiscountAmount(),
                line.getTaxableAmount(), line.getTaxAmount(), line.getNetAmount(), line.getCostAmount(),
                line.getMarginAmount(), line.getCreatedAt())).toList();
        return new SaleDto.SaleResponse(sale.getId(), sale.getOrganizationId(), sale.getStoreId(), sale.getRegisterId(),
                sale.getRegisterSessionId(), sale.getSaleNo(), sale.getSaleType(), sale.getStatus(), sale.getCustomerId(),
                sale.getEmployeeId(), sale.getBusinessDate(), sale.getSoldAt(), sale.getSubtotal(), sale.getDiscountAmount(),
                sale.getTaxAmount(), sale.getRoundingAmount(), sale.getGrandTotal(), sale.getCurrency(), sale.getOriginalSaleId(),
                sale.getIdempotencyKey(), sale.getVersion(), sale.getCreatedAt(), sale.getUpdatedAt(), lines);
    }
}
