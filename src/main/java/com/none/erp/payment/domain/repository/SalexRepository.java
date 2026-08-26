package com.none.erp.payment.domain.repository;

import java.math.BigDecimal;
import java.util.Optional;

public interface SalexRepository {
    Optional<BigDecimal> findTotalAmountById(Long id);
    default Optional<BigDecimal> findTotalAmountById(Long id, Long organizationId) {
        return findTotalAmountById(id);
    }
}