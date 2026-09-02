package com.none.erp.loyalty.application.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class LoyaltyDto {
    private LoyaltyDto() {}

    public record CreateAccountRequest(@Size(max = 60) String accountNo) {}

    public record AdjustPointsRequest(
            @NotNull BigDecimal points,
            @NotNull BigDecimal amount,
            @NotBlank @Size(max = 30) String transactionType,
            @Size(max = 80) String referenceNo,
            Long saleId,
            @Size(max = 100) String idempotencyKey
    ) {}

    public record AccountResponse(Long id, Long customerId, String accountNo, BigDecimal pointsBalance,
                                  BigDecimal monetaryBalance, String status, Long version,
                                  OffsetDateTime createdAt, OffsetDateTime updatedAt) {}

    public record TransactionResponse(Long id, Long accountId, Long saleId, String transactionType,
                                      BigDecimal points, BigDecimal amount, String referenceNo,
                                      OffsetDateTime createdAt) {}

    public record HistoryResponse(AccountResponse account, List<TransactionResponse> transactions) {}
}
