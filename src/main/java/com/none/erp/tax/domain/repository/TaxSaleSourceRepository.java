package com.none.erp.tax.domain.repository;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Read port over the sale-owned sales table for tax document creation (allowlisted cross-module
 * read). Only the columns needed to validate and anchor a tax document are exposed.
 */
public interface TaxSaleSourceRepository {

    Optional<SaleSource> findSaleSource(Long organizationId, Long saleId);

    /** Sale columns consumed when generating a tax document. */
    record SaleSource(Long storeId, Long customerId, LocalDate businessDate, String status) { }
}
