package com.jvjhs.erp.payment.domain.repository;

import com.jvjhs.erp.payment.domain.model.PaymentMethod;
import java.util.List;
import java.util.Optional;

public interface PaymentMethodRepository {
    PaymentMethod save(PaymentMethod paymentMethod);
    Optional<PaymentMethod> findById(Long id, Long organizationId);
    Optional<PaymentMethod> findByCode(String code);
    List<PaymentMethod> findAll(Long organizationId, int offset, int limit);
    void update(Long id, PaymentMethod paymentMethod);
    void deleteById(Long id);
    boolean existsByCode(String code);
    long count(Long organizationId);
}