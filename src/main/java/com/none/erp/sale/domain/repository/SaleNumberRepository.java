package com.none.erp.sale.domain.repository;

import java.time.LocalDate;

public interface SaleNumberRepository {
    long nextNumber(Long organizationId, Long storeId, LocalDate financialYearStart);
}
