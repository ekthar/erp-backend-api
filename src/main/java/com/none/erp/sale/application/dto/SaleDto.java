package com.none.erp.sale.application.dto;

import com.none.erp.shared.infrastructure.validation.Exists;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class SaleDto {
    private SaleDto() {}

    public record CreateSaleRequest(
            @NotNull @Exists(table = "stores") Long storeId,
            @NotNull @Exists(table = "registers") Long registerId,
            @NotNull @Exists(table = "register_sessions", organizationScoped = false) Long registerSessionId,
            @Exists(table = "customers", organizationScoped = false) Long customerId,
            @Exists(table = "employees") Long employeeId,
            @NotBlank @Size(max = 30) String saleType,
            @NotBlank @Size(max = 3) String currency,
            @NotBlank @Size(max = 100) String idempotencyKey,
            LocalDate businessDate,
            @NotEmpty @Valid List<CreateSaleLineRequest> lines,
            @Valid List<TaxSnapshotRequest> taxes
    ) {}

    public record TaxSnapshotRequest(
            @NotBlank @Size(max = 30) String taxCode,
            @NotBlank @Size(max = 30) String taxComponent,
            @NotNull @Digits(integer = 4, fraction = 4) BigDecimal rate,
            @NotNull @DecimalMin(value = "0.0") @Digits(integer = 16, fraction = 2) BigDecimal taxableAmount,
            @NotNull @DecimalMin(value = "0.0") @Digits(integer = 16, fraction = 2) BigDecimal taxAmount
    ) {}

    public record CreateSaleLineRequest(
            @NotNull @PositiveOrZero Integer lineNo,
            @NotNull @Exists(table = "products") Long productId,
            @Exists(table = "product_variants", organizationScoped = false) Long productVariantId,
            @Exists(table = "product_batches", organizationScoped = false) Long productBatchId,
            @NotNull @Exists(table = "product_units", organizationScoped = false) Long productUnitId,
            @Size(max = 100) String barcode,
            @NotNull @DecimalMin(value = "0.000001") @Digits(integer = 12, fraction = 6) BigDecimal quantity,
            @NotNull @DecimalMin(value = "0.0") @Digits(integer = 12, fraction = 6) BigDecimal freeQuantity,
            @NotNull @DecimalMin(value = "0.0") @Digits(integer = 12, fraction = 6) BigDecimal unitPrice,
            @NotNull @DecimalMin(value = "0.0") @Digits(integer = 16, fraction = 2) BigDecimal discountAmount,
            @DecimalMin(value = "0.0") @Digits(integer = 16, fraction = 2) BigDecimal taxableAmount,
            @DecimalMin(value = "0.0") @Digits(integer = 16, fraction = 2) BigDecimal taxAmount,
            @NotNull @DecimalMin(value = "0.0") @Digits(integer = 16, fraction = 2) BigDecimal costAmount
    ) {}

    public record CompletionRequest(
            @NotNull @PositiveOrZero Long expectedVersion,
            @NotEmpty @Valid List<PaymentAllocationRequest> payments
    ) {}

    public record CompletionResponse(
            SaleResponse sale,
            BigDecimal paidAmount,
            BigDecimal changeAmount
    ) {}

    public record PaymentAllocationRequest(
            @NotNull @Exists(table = "payment_methods") Long paymentMethodId,
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 16, fraction = 2) BigDecimal amount,
            @Size(max = 100) String referenceNo,
            @Size(max = 100) String authorizationCode,
            @NotBlank @Size(max = 20) String status,
            OffsetDateTime paidAt,
            Long receivedBy
    ) {}

    public record CreateReturnRequest(
            @NotBlank @Size(max = 100) String idempotencyKey,
            @NotBlank @Size(max = 200) String reason,
            @NotNull @Exists(table = "payment_methods") Long refundPaymentMethodId,
            @NotEmpty @Valid List<ReturnLineRequest> lines
    ) {}

    public record ReturnLineRequest(
            @NotNull Long originalSaleLineId,
            @NotNull @DecimalMin(value = "0.000001") @Digits(integer = 12, fraction = 6) BigDecimal quantity
    ) {}

    public record ReturnLineResponse(
            Long id,
            Long originalSaleLineId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            BigDecimal quantity,
            BigDecimal refundAmount,
            OffsetDateTime createdAt
    ) {}

    public record ReturnResponse(
            Long id,
            Long organizationId,
            Long saleId,
            String returnNo,
            String reason,
            String status,
            BigDecimal refundAmount,
            OffsetDateTime returnedAt,
            OffsetDateTime createdAt,
            String idempotencyKey,
            List<ReturnLineResponse> lines
    ) {}

    public record VoidRequest(
            @NotBlank @Size(max = 500) String reason,
            @NotNull @PositiveOrZero Long expectedVersion
    ) {}

    public record RecalculateRequest(
            @NotNull @PositiveOrZero Long expectedVersion
    ) {}

    public record SaleLineResponse(
            Long id,
            Integer lineNo,
            Long productId,
            Long productVariantId,
            Long productBatchId,
            Long productUnitId,
            String barcode,
            BigDecimal quantity,
            BigDecimal freeQuantity,
            BigDecimal unitPrice,
            BigDecimal grossAmount,
            BigDecimal discountAmount,
            BigDecimal taxableAmount,
            BigDecimal taxAmount,
            BigDecimal netAmount,
            BigDecimal costAmount,
            BigDecimal marginAmount,
            OffsetDateTime createdAt
    ) {}

    public record SaleResponse(
            Long id,
            Long organizationId,
            Long storeId,
            Long registerId,
            Long registerSessionId,
            String saleNo,
            String saleType,
            String status,
            Long customerId,
            Long employeeId,
            LocalDate businessDate,
            OffsetDateTime soldAt,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal roundingAmount,
            BigDecimal grandTotal,
            String currency,
            Long originalSaleId,
            String idempotencyKey,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            List<SaleLineResponse> lines
    ) {}
}
