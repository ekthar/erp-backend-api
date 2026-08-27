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

    /** Gateway webhook correlation: newest log row for a provider transaction id. */
    Optional<PaymentTransaction> findLatestByProviderAndTransactionId(String provider, String transactionId);

    /** Gateway webhook idempotency: whether this event was already recorded. */
    boolean existsByProviderAndTransactionIdAndStatus(String provider, String transactionId, String status);

    /** Gateway refund source: newest captured log row for a payment. */
    Optional<PaymentTransaction> findLatestByProviderAndPaymentIdAndStatus(String provider, Long paymentId, String status);
}