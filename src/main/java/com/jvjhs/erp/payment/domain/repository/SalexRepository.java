package com.jvjhs.erp.payment.domain.repository;

import java.math.BigDecimal;
import java.util.Optional;

public interface SalexRepository {
    Optional<BigDecimal> findTotalAmountById(Long id);
}