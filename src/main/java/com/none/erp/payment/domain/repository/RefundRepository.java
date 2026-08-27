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
    /** Targeted gateway-support updates; avoid full-row rewrites from webhook flows. */
    void updateStatus(Long id, String status);
    void updateGatewayRefundId(Long id, String gatewayRefundId);
    Optional<Refund> findByGatewayRefundId(String gatewayRefundId);
}