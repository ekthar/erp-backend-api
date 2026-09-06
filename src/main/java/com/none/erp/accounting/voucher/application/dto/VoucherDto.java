package com.none.erp.accounting.voucher.application.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** DTOs for the voucher API (create, read, print, void). */
public final class VoucherDto {
    private VoucherDto() { }

    public record VoucherLineRequest(
            @NotNull Long accountId,
            BigDecimal debit,
            BigDecimal credit,
            Long partyId,
            @Size(max = 40) String billNo,
            LocalDate billDate,
            Long costCenterId,
            @Size(max = 300) String narration
    ) { }

    /**
     * Create request. {@code excessShortageAccountId} / {@code excessShortageAmount}
     * are CONTRA-only passthrough fields: when provided, one extra debit line is
     * appended on the excess/shortage account for the given amount; the caller is
     * responsible for the entry still balancing (the posting engine enforces it and
     * rejects unbalanced entries).
     */
    public record CreateVoucherRequest(
            @NotBlank String voucherType,
            @NotNull LocalDate voucherDate,
            LocalDate referenceDate,
            Long cashBankAccountId,
            Long costCenterId,
            @Size(max = 40) String chequeNumber,
            @Size(max = 500) String narration,
            boolean billWise,
            Long excessShortageAccountId,
            BigDecimal excessShortageAmount,
            @NotEmpty @Valid List<VoucherLineRequest> lines
    ) { }

    public record VoucherLineResponse(
            Long id, Integer lineNo, Long accountId,
            BigDecimal debit, BigDecimal credit,
            Long partyId, String billNo, LocalDate billDate,
            Long costCenterId, String narration
    ) { }

    public record VoucherResponse(
            Long id, Long organizationId, String voucherType, String voucherNo,
            LocalDate voucherDate, LocalDate referenceDate,
            Long cashBankAccountId, Long costCenterId, String chequeNumber,
            String narration, boolean billWise, BigDecimal totalAmount,
            String status, Long journalEntryId, Long version,
            OffsetDateTime createdAt, OffsetDateTime updatedAt,
            List<VoucherLineResponse> lines
    ) { }

    /** Body of the void endpoint; {@code expectedVersion} enables optimistic locking when provided. */
    public record VoidVoucherRequest(Long expectedVersion) { }

    public record VoucherPrintLine(
            Integer lineNo, Long accountId, String accountCode, String accountName,
            BigDecimal debit, BigDecimal credit, Long partyId,
            String billNo, LocalDate billDate, Long costCenterId, String narration
    ) { }

    public record VoucherPrintResponse(
            Long id, String orgName, String orgCode,
            String voucherNo, String voucherType, LocalDate voucherDate, LocalDate referenceDate,
            Long cashBankAccountId, String cashBankAccountName, String chequeNumber,
            String narration, boolean billWise, BigDecimal totalAmount, String status,
            String totalAmountInWords, List<VoucherPrintLine> lines
    ) { }
}
