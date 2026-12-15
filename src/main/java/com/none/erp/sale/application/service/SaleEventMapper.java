package com.none.erp.sale.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.event.SaleCompletedEvent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Serializes sale snapshots for audit records, the sale outbox event payload, and maps the
 * aggregate to the in-process {@link SaleCompletedEvent}. Shared by {@link SaleService}
 * (audit JSON) and {@link SaleCompletionService} (completion outbox/event/audit).
 */
final class SaleEventMapper {

    private SaleEventMapper() {
    }

    static String toAuditJson(Sale sale, ObjectMapper objectMapper) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", sale.getId());
        snapshot.put("storeId", sale.getStoreId());
        snapshot.put("registerId", sale.getRegisterId());
        snapshot.put("registerSessionId", sale.getRegisterSessionId());
        snapshot.put("saleNo", sale.getSaleNo());
        snapshot.put("status", sale.getStatus());
        snapshot.put("grandTotal", sale.getGrandTotal());
        snapshot.put("currency", sale.getCurrency());
        snapshot.put("version", sale.getVersion());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize sale audit snapshot", exception);
        }
    }

    static String toSaleEventJson(Sale sale, ObjectMapper objectMapper) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventType", "SALE_COMPLETED");
        event.put("saleId", sale.getId());
        event.put("saleNo", sale.getSaleNo());
        event.put("storeId", sale.getStoreId());
        event.put("businessDate", sale.getBusinessDate());
        event.put("currency", sale.getCurrency());
        event.put("subtotal", sale.getSubtotal());
        event.put("discountAmount", sale.getDiscountAmount());
        event.put("taxAmount", sale.getTaxAmount());
        event.put("grandTotal", sale.getGrandTotal());
        event.put("lines", sale.getLines());
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize sale completion event", exception);
        }
    }

    static SaleCompletedEvent toSaleCompletedEvent(Sale sale) {
        List<SaleCompletedEvent.Line> lines = sale.getLines().stream()
                .map(line -> new SaleCompletedEvent.Line(
                        line.getLineNo(), line.getProductId(), line.getQuantity(),
                        line.getTaxableAmount(), line.getTaxAmount(), line.getNetAmount()))
                .toList();
        return new SaleCompletedEvent(
                sale.getId(), sale.getSaleNo(), sale.getOrganizationId(), sale.getStoreId(), sale.getCustomerId(),
                sale.getBusinessDate(), sale.getCurrency(), sale.getSubtotal(), sale.getDiscountAmount(),
                sale.getTaxAmount(), sale.getGrandTotal(), lines, sale.getSoldAt());
    }
}
