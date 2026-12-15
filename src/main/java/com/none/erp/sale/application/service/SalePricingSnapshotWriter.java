package com.none.erp.sale.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleLine;
import com.none.erp.sale.domain.repository.SalePricingSnapshotRepository;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class SalePricingSnapshotWriter {
    private final SalePricingSnapshotRepository snapshotRepository;
    private final ObjectMapper objectMapper;

    public SalePricingSnapshotWriter(SalePricingSnapshotRepository snapshotRepository, ObjectMapper objectMapper) {
        this.snapshotRepository = snapshotRepository;
        this.objectMapper = objectMapper;
    }

    public void capture(Sale sale) {
        Map<String, Object> quote = new LinkedHashMap<>();
        quote.put("saleNo", sale.getSaleNo());
        quote.put("currency", sale.getCurrency());
        quote.put("subtotal", sale.getSubtotal());
        quote.put("discountAmount", sale.getDiscountAmount());
        quote.put("taxAmount", sale.getTaxAmount());
        quote.put("roundingAmount", sale.getRoundingAmount());
        quote.put("grandTotal", sale.getGrandTotal());
        quote.put("lines", sale.getLines().stream().map(this::line).toList());
        String json;
        try { json = objectMapper.writeValueAsString(quote); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Sale pricing snapshot could not be serialized", e); }
        snapshotRepository.upsertSnapshot(sale.getOrganizationId(), sale.getId(), "SALE_SERVICE_V1", json);
    }

    private Map<String, Object> line(SaleLine line) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("lineNo", line.getLineNo());
        value.put("productId", line.getProductId());
        value.put("variantId", line.getProductVariantId());
        value.put("productUnitId", line.getProductUnitId());
        value.put("quantity", line.getQuantity());
        value.put("freeQuantity", line.getFreeQuantity());
        value.put("unitPrice", line.getUnitPrice());
        value.put("grossAmount", line.getGrossAmount());
        value.put("discountAmount", line.getDiscountAmount());
        value.put("taxableAmount", line.getTaxableAmount());
        value.put("taxAmount", line.getTaxAmount());
        value.put("netAmount", line.getNetAmount());
        value.put("costAmount", line.getCostAmount());
        return value;
    }
}
