package com.none.erp.payment.domain.repository;

import com.none.erp.payment.application.dto.PaymentDto.PageResult;
import com.none.erp.payment.domain.model.Refund;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface RefundRepository {
    Refund save(Refund refund);
    Optional<Refund> findByIdAndOrganizationId(Long id, Long organizationId);
    List<Refund> findBySaleIdAndOrganizationId(Long saleId, Long organizationId);
    List<Refund> findByPaymentIdAndOrganizationId(Long paymentId, Long organizationId);
    PageResult<Refund> findAllWithSearch(Long organizationId, String search, int offset, int limit);
    void update(Long id, Refund refund);
    void deleteById(Long id);
    Optional<Refund> findById(Long id);
    Optional<BigDecimal> findTotalRefundedAmountBySaleId(Long saleId);
    Optional<BigDecimal> findTotalRefundedAmountByPaymentId(Long paymentId);
    boolean existsBySaleIdAndStatusIn(Long saleId, List<String> statuses);
    boolean existsByPaymentIdAndStatusIn(Long paymentId, List<String> statuses);

    boolean claimApprovedForProcessing(Long refundId, Long organizationId);

    /**
     * Serializes refund-cap validation for one payment (or sale) within the current
     * transaction by acquiring a PostgreSQL transaction-scoped advisory lock, mirroring
     * the sale capture idempotency lock idiom. Closes the check-then-insert race on
     * refund creation.
     */
    void lockRefundCapKey(Long organizationId, Long paymentId, Long saleId);

    default Optional<BigDecimal> findTotalRefundedAmountBySaleId(Long saleId, Long organizationId) {
        return findTotalRefundedAmountBySaleId(saleId);
    }

    default Optional<BigDecimal> findTotalRefundedAmountByPaymentId(Long paymentId, Long organizationId) {
        return findTotalRefundedAmountByPaymentId(paymentId);
    }

    default boolean existsBySaleIdAndStatusIn(Long saleId, List<String> statuses, Long organizationId) {
        return existsBySaleIdAndStatusIn(saleId, statuses);
    }

    default boolean existsByPaymentIdAndStatusIn(Long paymentId, List<String> statuses, Long organizationId) {
        return existsByPaymentIdAndStatusIn(paymentId, statuses);
    }
}