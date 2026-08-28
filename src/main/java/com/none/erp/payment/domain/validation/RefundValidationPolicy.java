package com.none.erp.payment.domain.validation;

import com.none.erp.payment.application.dto.PaymentRefundDto;
import com.none.erp.payment.domain.enums.RefundStatus;
import com.none.erp.payment.domain.repository.PaymentRepository;
import com.none.erp.payment.domain.repository.RefundRepository;
import com.none.erp.payment.domain.repository.SalexRepository;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
public class RefundValidationPolicy {

    private final PaymentRepository paymentRepository;
    private final SalexRepository salexRepository;
    private final RefundRepository refundRepository;

    public RefundValidationPolicy(PaymentRepository paymentRepository,
            SalexRepository salexRepository,
            RefundRepository refundRepository) {
        this.paymentRepository = paymentRepository;
        this.salexRepository = salexRepository;
        this.refundRepository = refundRepository;
    }

    public PaymentRefundDto.RefundCalculationResult validateAndCalculate(PaymentRefundDto.CreateRefundRequest request) {
        return validateAndCalculate(request, CurrentUserContext.getEffectiveOrganizationId());
    }

    public PaymentRefundDto.RefundCalculationResult validateAndCalculate(
            PaymentRefundDto.CreateRefundRequest request, Long organizationId) {
        boolean hasPendingRefund = request.paymentId() != null
                ? refundRepository.existsByPaymentIdAndStatusIn(request.paymentId(), List.of(
                RefundStatus.PENDING_AUTHORIZATION.code()), organizationId)
                : refundRepository.existsBySaleIdAndStatusIn(request.saleId(), List.of(
                RefundStatus.PENDING_AUTHORIZATION.code()), organizationId);
        if (hasPendingRefund) {
            throw new IllegalStateException("An active refund request is already being processed for this transaction.");
        }

        BigDecimal totalPaymentAmount;
        BigDecimal totalAlreadyRefunded;

        if (request.paymentId() != null) {
            totalPaymentAmount = paymentRepository.findAmountById(request.paymentId(), organizationId)
                    .orElseThrow(() -> new IllegalArgumentException("Payment not found with ID: " + request.paymentId()));
            totalAlreadyRefunded = refundRepository.findTotalRefundedAmountByPaymentId(request.paymentId(), organizationId)
                    .orElse(BigDecimal.ZERO);
        } else {
            totalPaymentAmount = salexRepository.findTotalAmountById(request.saleId(), organizationId)
                    .orElseThrow(() -> new IllegalArgumentException("Sale not found with ID: " + request.saleId()));
            totalAlreadyRefunded = refundRepository.findTotalRefundedAmountBySaleId(request.saleId(), organizationId)
                    .orElse(BigDecimal.ZERO);
        }

        BigDecimal maxRefundable = totalPaymentAmount.subtract(totalAlreadyRefunded);

        if (request.amount().compareTo(maxRefundable) > 0) {
            throw new IllegalArgumentException(
                    String.format("Refund amount (%s) exceeds maximum remaining refundable balance (%s).",
                            request.amount(), maxRefundable)
            );
        }

        PaymentRefundDto.RefundType type = request.amount().compareTo(maxRefundable) == 0
                ? PaymentRefundDto.RefundType.FULL
                : PaymentRefundDto.RefundType.PARTIAL;

        return new PaymentRefundDto.RefundCalculationResult(totalPaymentAmount, totalAlreadyRefunded, maxRefundable, type);
    }
}