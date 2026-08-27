package com.none.erp.tax.application.dto;

import com.none.erp.shared.infrastructure.validation.Exists;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class TaxDto {

    private TaxDto() {
    }

    public record CalculateRequest(
            @NotBlank String registrationState,
            @NotBlank String placeOfSupplyState,
            boolean taxInclusive,
            @NotNull @Valid List<Line> lines) {
    }

    public record Line(
            @NotNull Long productId,
            @NotBlank String hsnSac,
            @NotBlank String categoryCode,
            @NotNull @DecimalMin("0.00") BigDecimal taxableAmount,
            @NotNull @DecimalMin("0.00") BigDecimal gstRate,
            @DecimalMin("0.00") BigDecimal cessRate) {
    }

    public record CalculateResponse(
            BigDecimal taxableAmount,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal igst,
            BigDecimal cess,
            BigDecimal totalTax,
            List<LineResult> lines) {
    }

    public record LineResult(
            Long productId,
            String hsnSac,
            String categoryCode,
            BigDecimal taxableAmount,
            BigDecimal cgstRate,
            BigDecimal cgst,
            BigDecimal sgstRate,
            BigDecimal sgst,
            BigDecimal igstRate,
            BigDecimal igst,
            BigDecimal cessRate,
            BigDecimal cess) {
    }

    public record RegistrationRequest(
            @NotNull @Exists(table = "stores") Long storeId,
            @NotBlank String gstin,
            @NotBlank String stateCode,
            @NotBlank String legalName) {
    }

    public record RegistrationResponse(
            Long id,
            Long storeId,
            String gstin,
            String stateCode,
            String legalName,
            boolean active,
            Long version) {
    }

    public record CategoryRequest(
            @NotBlank String code,
            @NotBlank String name,
            String hsnSac) {
    }

    public record CategoryResponse(
            Long id,
            String code,
            String name,
            String hsnSac,
            boolean active,
            Long version) {
    }

    public record RateRequest(
            @NotNull @Exists(table = "tax_categories") Long categoryId,
            @NotBlank String component,
            @NotNull @DecimalMin("0.00") BigDecimal rate,
            @NotNull LocalDate validFrom,
            LocalDate validTo) {
    }

    public record RateResponse(
            Long id,
            Long categoryId,
            String component,
            BigDecimal rate,
            LocalDate validFrom,
            LocalDate validTo,
            Long version) {
    }

    public record DocumentCreateRequest(
            @NotNull @Exists(table = "sales") Long saleId,
            @NotNull @Exists(table = "gst_registrations") Long registrationId,
            @NotBlank String placeOfSupplyState,
            String customerGstin,
            @NotEmpty @Valid List<DocumentLine> lines) {
    }

    public record DocumentLine(
            @NotNull Long productId,
            @NotBlank String hsnSac,
            @NotBlank String categoryCode,
            @NotNull @DecimalMin("0.00") BigDecimal taxableAmount,
            @NotNull @DecimalMin("0.00") BigDecimal gstRate,
            @DecimalMin("0.00") BigDecimal cessRate) {
    }

    public record DocumentResponse(
            Long id,
            Long saleId,
            Long organizationId,
            Long storeId,
            String documentType,
            String invoiceNumber,
            String status,
            BigDecimal taxableAmount,
            BigDecimal taxAmount,
            String placeOfSupplyState,
            Long version) {
    }

    public record RevisionRequest(
            @NotNull Long expectedVersion,
            @NotEmpty @Valid List<DocumentLine> lines) {
    }

    public record CancelRequest(
            @NotNull Long expectedVersion,
            @NotBlank String reason) {
    }

    public record SubmitRequest(
            @NotNull @Exists(table = "tax_documents", organizationScoped = false) Long taxDocumentId,
            @NotBlank String idempotencyKey) {
    }

    public record EInvoiceCancelRequest(
            @NotBlank @Pattern(regexp = "[1-4]") String reasonCode,
            @NotBlank @Size(max = 100) String remarks) {
    }

    public record SubmissionResponse(
            Long id,
            Long taxDocumentId,
            String status,
            String irn,
            String ackNumber,
            String signedQr,
            String errorMessage,
            Integer attemptCount,
            OffsetDateTime acknowledgedAt) {
    }
}
