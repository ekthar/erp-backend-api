package com.none.erp.sale.domain.repository;

import com.none.erp.sale.domain.model.SaleTax;

import java.util.List;

public interface SaleTaxRepository {
    void createAll(Long saleId, List<SaleTax> taxes);

    void deleteBySaleId(Long saleId);

    /**
     * Overwrites the persisted tax snapshots for a sale, org-scoped, so recalculation
     * replaces stale rows atomically rather than appending to them.
     */
    void replaceAll(Long saleId, Long organizationId, List<SaleTax> taxes);
}
