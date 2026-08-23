package com.jvjhs.erp.payment.domain.validation;

import com.jvjhs.erp.payment.application.dto.PaymentRefundDto;
import com.jvjhs.erp.payment.domain.repository.PaymentRepository;
import com.jvjhs.erp.payment.domain.repository.RefundRepository;
import com.jvjhs.erp.payment.domain.repository.SalexRepository;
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
        boolean hasPendingRefund = request.paymentId() != null
                ? refundRepository.existsByPaymentIdAndStatusIn(request.paymentId(), List.of(
                PaymentRefundDto.RefundStatus.PENDING_AUTHORIZATION.name()))
                : refundRepository.existsBySaleIdAndStatusIn(request.saleId(), List.of(
                PaymentRefundDto.RefundStatus.PENDING_AUTHORIZATION.name()));
        if (hasPendingRefund) {
            throw new IllegalStateException("An active refund request is already being processed for this transaction.");
        }

        BigDecimal totalPaymentAmount;
        BigDecimal totalAlreadyRefunded;

        if (request.paymentId() != null) {
            totalPaymentAmount = paymentRepository.findAmountById(request.paymentId())
                    .orElseThrow(() -> new IllegalArgumentException("Payment not found with ID: " + request.paymentId()));
            totalAlreadyRefunded = refundRepository.findTotalRefundedAmountByPaymentId(request.paymentId())
                    .orElse(BigDecimal.ZERO);
        } else {
            totalPaymentAmount = salexRepository.findTotalAmountById(request.saleId())
                    .orElseThrow(() -> new IllegalArgumentException("Sale not found with ID: " + request.saleId()));
            totalAlreadyRefunded = refundRepository.findTotalRefundedAmountBySaleId(request.saleId())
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