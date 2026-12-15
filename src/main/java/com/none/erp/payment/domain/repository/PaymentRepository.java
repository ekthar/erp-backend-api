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

    /**
     * Idempotency lookup: the existing payment for an organization when the client-supplied
     * key has been used before. Returns empty when the key is new (or null).
     */
    Optional<Payment> findByIdempotencyKey(Long organizationId, String idempotencyKey);
    List<Payment> findBySaleIdAndOrganizationId(Long saleId, Long organizationId);
    PageResult<Payment> findAllWithSearch(Long organizationId, String search, int offset, int limit);

    /**
     * Keyset (cursor) variant of {@link #findAllWithSearch}: at most {@code limit} payments
     * with {@code id < afterId} ordered by {@code id DESC}, no COUNT and no OFFSET. The
     * caller pages by following {@code afterId = last row id} until an empty page.
     */
    List<Payment> findAllWithSearchAfter(Long organizationId, String search, Long afterId, int limit);

    /**
     * Optimistic-locking update: applies the new state only when the stored version still
     * matches {@code expectedVersion}, bumping the version on success. Returns empty when
     * the row was concurrently modified (or does not exist for the version).
     */
    Optional<Payment> update(Long id, Payment payment, Long expectedVersion);
    void deleteById(Long id);
    Optional<BigDecimal> findAmountById(Long id);
    default Optional<BigDecimal> findAmountById(Long id, Long organizationId) {
        return findAmountById(id);
    }
}