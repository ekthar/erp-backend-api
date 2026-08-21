package com.jvjhs.erp.payment.application.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

public class PaymentRefundDto {

    public record CreateRefundRequest(
            @NotNull Long saleId,
            Long paymentId, // Nullable per table schema
            @NotBlank @Size(max = 50) String refundNo,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotBlank @Size(max = 200) String reason,
            @Size(max = 25) String status,
            @NotNull OffsetDateTime refundedAt
    ) {}

    public record UpdateRefundRequest(
            @NotNull Long saleId,
            Long paymentId,
            @NotBlank @Size(max = 50) String refundNo,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotBlank @Size(max = 200) String reason,
            @NotBlank @Size(max = 20) String status,
            @NotNull OffsetDateTime refundedAt
    ) {}

    public record RefundResponse(
            Long id,
            Long organizationId,
            Long saleId,
            Long paymentId,
            String refundNo,
            BigDecimal amount,
            String reason,
            String status,
            OffsetDateTime refundedAt
    ) {}

    public enum RefundStatus {
        PENDING_AUTHORIZATION,
        APPROVED,
        REJECTED,
        PROCESSED,
        FAILED
    }

    public record AuthorizeRefundRequest(
            @NotNull(message = "Approval status (approved) must be specified")
            Boolean approved,

            @Size(max = 500, message = "Rejection or authorization reason cannot exceed 500 characters")
            String reason
    ) {}

    public record RefundCalculationResult(
            BigDecimal totalAmount,
            BigDecimal alreadyRefundedAmount,
            BigDecimal maxRefundableAmount,
            RefundType refundType
    ) {}

    public enum RefundType {
        FULL,
        PARTIAL
    }
}