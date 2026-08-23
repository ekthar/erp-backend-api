package com.none.erp.payment.domain.repository;

import com.none.erp.payment.application.dto.PaymentDto.PageResult;
import com.none.erp.payment.domain.model.PaymentTransaction;
import java.util.List;
import java.util.Optional;

public interface PaymentTransactionRepository {
    PaymentTransaction save(PaymentTransaction transaction);
    Optional<PaymentTransaction> findByIdAndOrganizationId(Long id, Long organizationId);
    List<PaymentTransaction> findByPaymentIdAndOrganizationId(Long paymentId, Long organizationId);
    PageResult<PaymentTransaction> findAllWithSearch(Long organizationId, String search, int offset, int limit);
}