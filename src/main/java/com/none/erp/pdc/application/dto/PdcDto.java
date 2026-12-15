package com.none.erp.pdc.application.dto;

import com.none.erp.shared.infrastructure.validation.Exists;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public final class PdcDto {

    private PdcDto() {
    }

    public record ChequeRequest(
            @NotBlank @Size(max = 40) String chequeNo,
            @NotNull @Exists(table = "accounts") Long bankAccountId,
            @NotNull @Exists(table = "accounts") Long counterLedgerAccountId,
            @Exists(table = "parties") Long partyId,
            @NotNull @DecimalMin(value = "0.01", message = "Amount must be greater than zero") BigDecimal amount,
            @NotNull LocalDate chequeDate,
            @NotNull LocalDate postDate,
            @Size(max = 40) String billNo
    ) {
    }

    public record ChequeUpdateRequest(
            @NotBlank @Size(max = 40) String chequeNo,
            @NotNull @Exists(table = "accounts") Long bankAccountId,
            @NotNull @Exists(table = "accounts") Long counterLedgerAccountId,
            @Exists(table = "parties") Long partyId,
            @NotNull @DecimalMin(value = "0.01", message = "Amount must be greater than zero") BigDecimal amount,
            @NotNull LocalDate chequeDate,
            @NotNull LocalDate postDate,
            @Size(max = 40) String billNo,
            @NotNull Long expectedVersion
    ) {
    }

    public record ClearRequest(
            @NotNull
            @Pattern(regexp = "CLEARED|NOT_CLEARED|BOUNCED", message = "Status must be CLEARED, NOT_CLEARED or BOUNCED")
            String status,
            @Size(max = 300) String narration,
            @NotNull Long expectedVersion
    ) {
    }

    public record ResubmitRequest(
            LocalDate postDate,
            @DecimalMin(value = "0.01", message = "Amount must be greater than zero") BigDecimal amount
    ) {
    }

    public record LimitRequest(
            @NotNull LocalDate limitDate,
            @NotNull @DecimalMin(value = "0.00", message = "Max total must be zero or greater") BigDecimal maxTotal
    ) {
    }

    public record LimitResponse(
            Long id,
            Long organizationId,
            LocalDate limitDate,
            BigDecimal maxTotal,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
    }

    /** Enriched cheque payload: all header fields (voucher print support) plus resolved names. */
    public record ChequeResponse(
            Long id,
            Long organizationId,
            String direction,
            String chequeNo,
            Long bankAccountId,
            String bankAccountName,
            Long counterLedgerAccountId,
            String counterLedgerName,
            Long partyId,
            String partyName,
            BigDecimal amount,
            LocalDate chequeDate,
            LocalDate postDate,
            String status,
            String billNo,
            Long resubmissionOfId,
            OffsetDateTime clearedAt,
            String clearNarration,
            Long journalEntryId,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
    }
}
