package com.none.erp.bankrecon.application.dto;

import com.none.erp.shared.infrastructure.validation.Exists;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class BankReconDto {

    private BankReconDto() {
    }

    // ------------------------------------------------------------------ requests

    public record StatementCreateRequest(
            @NotNull @Exists(table = "accounts") Long bankAccountId,
            @NotBlank @Size(max = 60) String statementRef,
            LocalDate fromDate,
            LocalDate toDate,
            @NotEmpty @Valid List<LineInput> lines
    ) {
    }

    /**
     * One statement line. Sign convention: amount &gt; 0 = money into the bank
     * (maps to a DEBIT journal line on the bank account), amount &lt; 0 = money
     * out (maps to a CREDIT). Zero amounts are rejected in the service layer.
     */
    public record LineInput(
            @NotNull @Positive Integer lineNo,
            @NotNull LocalDate valueDate,
            @Size(max = 300) String description,
            @Size(max = 60) String referenceNo,
            @NotNull BigDecimal amount
    ) {
    }

    public record StatementDeleteRequest(@NotNull Long expectedVersion) {
    }

    public record MatchRequest(
            @NotNull Long journalEntryId,
            @NotNull Long expectedVersion
    ) {
    }

    /**
     * Posting an unmatched line: {@code accountId} is the counter ledger
     * (e.g. bank-charges expense for money-out lines, interest income for
     * money-in lines).
     */
    public record PostRequest(
            @NotNull @Exists(table = "accounts") Long accountId,
            @Size(max = 300) String narration,
            @NotNull Long expectedVersion
    ) {
    }

    public record LineActionRequest(@NotNull Long expectedVersion) {
    }

    // ------------------------------------------------------------------ responses

    public record StatementResponse(
            Long id,
            Long organizationId,
            Long bankAccountId,
            String bankAccountName,
            String statementRef,
            LocalDate fromDate,
            LocalDate toDate,
            String status,
            Long importedBy,
            OffsetDateTime importedAt,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
    }

    public record StatementDetailResponse(
            StatementResponse statement,
            List<LineResponse> lines
    ) {
    }

    public record LineResponse(
            Long id,
            Long statementId,
            Long organizationId,
            Integer lineNo,
            LocalDate valueDate,
            String description,
            String referenceNo,
            BigDecimal amount,
            String matchStatus,
            String matchType,
            Long matchedJournalEntryId,
            Long postedJournalEntryId,
            OffsetDateTime matchedAt,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
    }

    public record AutoMatchResponse(
            Long statementId,
            int matchedCount,
            int unmatchedCount
    ) {
    }

    /** Statement-level reconciliation summary: counts and signed-bucket totals. */
    public record StatementSummaryResponse(
            Long statementId,
            String statementRef,
            Long bankAccountId,
            String bankAccountName,
            String status,
            long totalLines,
            long matchedCount,
            long unmatchedCount,
            long ignoredCount,
            BigDecimal matchedMoneyIn,
            BigDecimal matchedMoneyOut,
            BigDecimal unmatchedMoneyIn,
            BigDecimal unmatchedMoneyOut
    ) {
    }

    public record ImportResponse(
            int totalRows,
            int importedRows,
            int skippedRows,
            List<RowError> errors
    ) {
    }

    public record RowError(int rowNumber, String error) {
    }
}
