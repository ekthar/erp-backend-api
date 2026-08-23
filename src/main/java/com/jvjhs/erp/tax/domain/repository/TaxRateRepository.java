package com.jvjhs.erp.tax.domain.repository;

import com.jvjhs.erp.tax.domain.model.TaxRate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TaxRateRepository {

    TaxRate create(Long categoryId, String component, BigDecimal rate, LocalDate validFrom, LocalDate validTo);

    Optional<TaxRate> findById(Long id);

    List<TaxRate> findByCategoryId(Long organizationId, Long categoryId);

    List<TaxRate> findAll(Long organizationId);

    boolean overlaps(Long categoryId, String component, LocalDate validFrom, LocalDate validTo);
}
