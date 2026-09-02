package com.none.erp.payment.domain.validation;

import com.none.erp.payment.application.dto.PaymentRefundDto;
import com.none.erp.payment.domain.enums.RefundStatus;
import com.none.erp.payment.domain.repository.PaymentRepository;
import com.none.erp.payment.domain.repository.RefundRepository;
import com.none.erp.payment.domain.repository.SalexRepository;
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

    public PaymentRefundDto.RefundCalculationResult validateAndCalculate(
            PaymentRefundDto.CreateRefundRequest request, Long organizationId) {
        // Serialize check-then-insert for the same payment/sale so two concurrent refund
        // requests cannot both pass the remaining-refundable cap before either commits.
        refundRepository.lockRefundCapKey(organizationId, request.paymentId(), request.saleId());

        boolean hasPendingRefund = request.paymentId() != null
                ? refundRepository.existsByPaymentIdAndStatusIn(request.paymentId(), List.of(
                RefundStatus.PENDING_AUTHORIZATION.code()), organizationId)
                : refundRepository.existsBySaleIdAndStatusIn(request.saleId(), List.of(
                RefundStatus.PENDING_AUTHORIZATION.code()), organizationId);
        if (hasPendingRefund) {
            throw new IllegalStateException("An active refund request is already being processed for this transaction.");
        }

        BigDecimal totalPaymentAmount;

        if (request.paymentId() != null) {
            totalPaymentAmount = paymentRepository.findAmountById(request.paymentId(), organizationId)
                    .orElseThrow(() -> new IllegalArgumentException("Payment not found with ID: " + request.paymentId()));
        } else {
            totalPaymentAmount = salexRepository.findTotalAmountById(request.saleId(), organizationId)
                    .orElseThrow(() -> new IllegalArgumentException("Sale not found with ID: " + request.saleId()));
        }
        BigDecimal totalAlreadyRefunded = totalRefundedAgainst(request.paymentId(), request.saleId(), organizationId);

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

    /**
     * Re-validates a refund amount against the remaining-refundable cap without the
     * pending-refund check, used when an existing PENDING_AUTHORIZATION refund is edited.
     * Pending refunds do not count toward the cap, so the refund being edited is not
     * double-counted against its own new amount.
     */
    public void validateAmountWithinRemainingCap(Long saleId, Long paymentId, BigDecimal amount, Long organizationId) {
        BigDecimal totalPaymentAmount;
        if (paymentId != null) {
            totalPaymentAmount = paymentRepository.findAmountById(paymentId, organizationId)
                    .orElseThrow(() -> new IllegalArgumentException("Payment not found with ID: " + paymentId));
        } else {
            totalPaymentAmount = salexRepository.findTotalAmountById(saleId, organizationId)
                    .orElseThrow(() -> new IllegalArgumentException("Sale not found with ID: " + saleId));
        }
        BigDecimal maxRefundable = totalPaymentAmount.subtract(totalRefundedAgainst(paymentId, saleId, organizationId));

        if (amount.compareTo(maxRefundable) > 0) {
            throw new IllegalArgumentException(
                    String.format("Refund amount (%s) exceeds maximum remaining refundable balance (%s).",
                            amount, maxRefundable)
            );
        }
    }

    private BigDecimal totalRefundedAgainst(Long paymentId, Long saleId, Long organizationId) {
        return paymentId != null
                ? refundRepository.findTotalRefundedAmountByPaymentId(paymentId, organizationId)
                        .orElse(BigDecimal.ZERO)
                : refundRepository.findTotalRefundedAmountBySaleId(saleId, organizationId)
                        .orElse(BigDecimal.ZERO);
    }
}