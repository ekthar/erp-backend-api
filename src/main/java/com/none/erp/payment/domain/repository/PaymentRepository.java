package com.none.erp.payment.domain.repository;

import com.none.erp.payment.application.dto.PaymentDto.PageResult;
import com.none.erp.payment.domain.model.Payment;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository {
    Payment save(Payment payment);
    Optional<Payment> findById(Long id);
    Optional<Payment> findByIdAndOrganizationId(Long id, Long organizationId);
    List<Payment> findBySaleIdAndOrganizationId(Long saleId, Long organizationId);
    PageResult<Payment> findAllWithSearch(Long organizationId, String search, int offset, int limit);
    void update(Long id, Payment payment);
    void deleteById(Long id);
    Optional<BigDecimal> findAmountById(Long id);
    /** Targeted status transition used by gateway webhook confirmations. */
    void updateStatus(Long id, String status);
}