package com.none.erp.sale.domain.repository;

import com.none.erp.sale.domain.model.Sale;

import java.util.List;
import java.util.Optional;

public interface SaleRepository {
    Sale create(Sale sale);
    Optional<Sale> findById(Long id, Long organizationId);
    void lockForUpdate(Long id, Long organizationId);
    void lockIdempotencyKey(Long organizationId, String idempotencyKey);
    Optional<Sale> findByIdempotencyKey(String key, Long organizationId);
    Optional<Sale> updateStatus(Long id, Long organizationId, String status, Long expectedVersion, java.time.OffsetDateTime updatedAt);
    Optional<Sale> updateTotals(Long id, Long organizationId, java.math.BigDecimal subtotal,
                                java.math.BigDecimal discountAmount, java.math.BigDecimal taxAmount,
                                java.math.BigDecimal grandTotal, Long expectedVersion,
                                java.time.OffsetDateTime updatedAt);
    List<Sale> findAll(Long organizationId, String status, Long storeId, Long registerId, Long employeeId,
                       java.time.LocalDate businessDate, String search, int limit, int offset);
    long count(Long organizationId, String status, Long storeId, Long registerId, Long employeeId,
               java.time.LocalDate businessDate, String search);
}
