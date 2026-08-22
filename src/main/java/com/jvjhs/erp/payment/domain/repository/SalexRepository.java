package com.jvjhs.erp.payment.domain.repository;

import com.jvjhs.erp.payment.application.dto.PaymentDto.PageResult;
import com.jvjhs.erp.payment.domain.model.Refund;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface SalexRepository {
    Optional<BigDecimal> findTotalAmountById(Long id);
}