package com.ruledbooks.erp.tax.application.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;

public final class TaxDto {
    private TaxDto() {}
    public record CalculateRequest(@NotBlank String registrationState, @NotBlank String placeOfSupplyState, boolean taxInclusive, @NotNull @Valid List<Line> lines) {}
    public record Line(@NotNull Long productId, @NotBlank String hsnSac, @NotBlank String categoryCode, @NotNull @DecimalMin("0.00") BigDecimal taxableAmount, @NotNull @DecimalMin("0.00") BigDecimal gstRate, @DecimalMin("0.00") BigDecimal cessRate) {}
    public record CalculateResponse(BigDecimal taxableAmount, BigDecimal cgst, BigDecimal sgst, BigDecimal igst, BigDecimal cess, BigDecimal totalTax, List<LineResult> lines) {}
    public record LineResult(Long productId, String hsnSac, String categoryCode, BigDecimal taxableAmount, BigDecimal cgstRate, BigDecimal cgst, BigDecimal sgstRate, BigDecimal sgst, BigDecimal igstRate, BigDecimal igst, BigDecimal cessRate, BigDecimal cess) {}
    public record SubmitRequest(@NotNull Long taxDocumentId, @NotBlank String idempotencyKey) {}
    public record SubmissionResponse(Long id, Long taxDocumentId, String status, String irn, String ackNumber, String signedQr, String errorMessage, Integer attemptCount) {}
}
