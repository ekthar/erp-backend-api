package com.none.erp.accounting.application.dto;

import com.none.erp.shared.infrastructure.validation.Exists;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class AccountingDto {
    private AccountingDto() { }

    public record CreateAccountGroupRequest(
            Long parentId,
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 120) String name,
            @Size(max = 30) String shortName,
            @NotBlank @Size(max = 30) String groupType
    ) { }

    public record UpdateAccountGroupRequest(
            @NotBlank @Size(max = 120) String name,
            @Size(max = 30) String shortName,
            Long parentId,
            @Size(max = 30) String groupType,
            boolean active,
            @NotNull Long expectedVersion
    ) { }

    public record AccountGroupResponse(
            Long id, Long organizationId, Long parentId, String code, String name,
            String shortName, String groupType, boolean system, boolean active, Long version,
            OffsetDateTime createdAt, OffsetDateTime updatedAt
    ) { }

    public record CreateAccountRequest(
            @Exists(table = "account_groups", organizationScoped = true)
            @NotNull Long accountGroupId,
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 30) String accountType,
            @Size(min = 3, max = 3) String currency,
            boolean controlAccount
    ) { }

    public record UpdateAccountRequest(
            @NotBlank @Size(max = 150) String name,
            @NotNull Long accountGroupId,
            boolean controlAccount,
            boolean active,
            @NotNull Long expectedVersion
    ) { }

    public record AccountResponse(
            Long id, Long organizationId, Long accountGroupId, String code, String name,
            String accountType, String currency, boolean controlAccount, boolean active, Long version,
            OffsetDateTime createdAt, OffsetDateTime updatedAt
    ) { }

    // --- Posting rules --------------------------------------------------------

    public record CreatePostingRuleRequest(
            @NotBlank @Size(max = 40) String sourceType,
            @NotBlank @Size(max = 40) String ruleKey,
            @NotNull Long accountId
    ) { }

    public record UpdatePostingRuleRequest(
            @NotNull Long accountId,
            boolean active,
            @NotNull Long expectedVersion
    ) { }

    public record PostingRuleResponse(
            Long id, Long organizationId, String sourceType, String ruleKey, Long accountId,
            boolean active, Long version, OffsetDateTime createdAt, OffsetDateTime updatedAt
    ) { }

    // --- AR/AP ----------------------------------------------------------------

    public record SubLedgerEntryResponse(
            Long id, Long partyId, String documentType, Long documentId,
            BigDecimal debit, BigDecimal credit, BigDecimal balance, LocalDate dueDate
    ) { }

    public record PartyBalanceResponse(
            Long partyId, BigDecimal totalDebit, BigDecimal totalCredit, BigDecimal balance, int openItems
    ) { }

    public record AgingBucketResponse(
            Long partyId, BigDecimal current, BigDecimal days1To30, BigDecimal days31To60,
            BigDecimal days61To90, BigDecimal days90Plus, BigDecimal total
    ) { }

    public record AgingReportResponse(LocalDate asOf, List<AgingBucketResponse> parties, AgingBucketResponse totals) { }

    public record JournalLineRequest(
            @NotNull Long accountId,
            @NotNull @DecimalMin("0.00") BigDecimal debit,
            @NotNull @DecimalMin("0.00") BigDecimal credit,
            Long partyId,
            Long costCenterId,
            @Size(max = 100) String referenceNo,
            @Size(max = 300) String narration
    ) { }

    public record PostJournalRequest(
            @NotNull LocalDate entryDate,
            @NotBlank @Size(max = 40) String sourceType,
            Long sourceId,
            @Size(max = 300) String narration,
            @NotEmptyLines @Valid List<JournalLineRequest> lines
    ) { }

    public record JournalLineResponse(Long id, Long accountId, BigDecimal debit, BigDecimal credit,
                                      Long partyId, Long costCenterId, String referenceNo, String narration) { }

    public record JournalEntryResponse(
            Long id, Long organizationId, Long storeId, String entryNo, LocalDate entryDate,
            String sourceType, Long sourceId, String narration, String status,
            OffsetDateTime postedAt, List<JournalLineResponse> lines
    ) { }

    public record TrialBalanceLine(Long accountId, String code, String name,
                                   BigDecimal debit, BigDecimal credit, BigDecimal balance) { }

    public record TrialBalanceResponse(LocalDate from, LocalDate to,
                                       List<TrialBalanceLine> lines,
                                       BigDecimal totalDebit, BigDecimal totalCredit) { }

    /** Bean validation annotation kept local to avoid accepting an empty journal payload. */
    @jakarta.validation.Constraint(validatedBy = NonEmptyLinesValidator.class)
    @java.lang.annotation.Target({java.lang.annotation.ElementType.FIELD, java.lang.annotation.ElementType.PARAMETER, java.lang.annotation.ElementType.TYPE_USE})
    @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
    public @interface NotEmptyLines {
        String message() default "At least two journal lines are required";
        Class<?>[] groups() default {};
        Class<? extends jakarta.validation.Payload>[] payload() default {};
    }

    public static final class NonEmptyLinesValidator implements jakarta.validation.ConstraintValidator<NotEmptyLines, List<?>> {
        @Override public boolean isValid(List<?> value, jakarta.validation.ConstraintValidatorContext context) {
            return value != null && value.size() >= 2;
        }
    }
}
