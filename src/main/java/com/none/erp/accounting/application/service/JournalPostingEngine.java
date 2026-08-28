package com.none.erp.accounting.application.service;

import com.none.erp.accounting.application.contract.LedgerPostingContract;
import com.none.erp.accounting.domain.enums.JournalEntryStatus;
import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.JournalEntry;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The single, reusable balanced-journal posting implementation.
 *
 * <p>Both the manual posting endpoint (via {@code AccountingService}) and future
 * event-driven postings (via {@link LedgerPostingContract}) share this one component,
 * so validation and persistence logic is never duplicated. Responsibilities:</p>
 * <ol>
 *   <li>validate each line is debit-XOR-credit,</li>
 *   <li>validate every account is active and organization-owned,</li>
 *   <li>validate {@code totalDebit == totalCredit} and {@code > 0} with at least two lines,</li>
 *   <li>enforce idempotency on {@code (organizationId, sourceType, sourceId)}, and</li>
 *   <li>persist the header + lines as a {@code POSTED} entry.</li>
 * </ol>
 */
@Service
public class JournalPostingEngine implements LedgerPostingContract {

    private static final int MIN_LINES = 2;

    private final AccountingRepository repository;

    public JournalPostingEngine(AccountingRepository repository) {
        this.repository = repository;
    }

    /**
     * Validates and posts a balanced entry, returning the persisted aggregate.
     * Idempotent: if a POSTED entry already exists for the source, it is returned as-is.
     */
    @Transactional
    public JournalEntry post(PostingRequest request) {
        Long organizationId = require(request.organizationId(), "organizationId");
        String sourceType = normalizeSource(request.sourceType());

        if (request.sourceId() != null) {
            var existing = repository.findPostedSourceEntry(organizationId, sourceType, request.sourceId());
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        List<PostingLine> lines = request.lines();
        validate(organizationId, lines);

        JournalEntry entry = new JournalEntry(organizationId, request.storeId(), request.entryDate(),
                sourceType, request.sourceId(), request.narration(), JournalEntryStatus.POSTED.code());
        entry.setEntryNo(entryNo(sourceType, request.sourceId()));
        entry.setPostedAt(OffsetDateTime.now());
        for (PostingLine line : lines) {
            entry.addLine(new JournalEntry.Line(line.accountId(), money(line.debit()), money(line.credit()),
                    line.partyId(), line.costCenterId(), line.referenceNo(), line.narration()));
        }
        return repository.saveJournalEntry(entry);
    }

    @Override
    @Transactional
    public Long postBalancedEntry(LedgerPostingCommand command) {
        List<PostingLine> lines = command.lines().stream()
                .map(l -> new PostingLine(l.accountId(), l.debit(), l.credit(), l.partyId(),
                        l.costCenterId(), l.referenceNo(), l.narration()))
                .toList();
        JournalEntry posted = post(new PostingRequest(command.organizationId(), command.storeId(),
                command.entryDate(), command.sourceType(), command.sourceId(), command.narration(), lines));
        return posted.getId();
    }

    /**
     * Validates the proposed lines without persisting. Reusable for a dry-run or a
     * caller that wants to fail fast before building an aggregate.
     */
    public void validate(Long organizationId, List<PostingLine> lines) {
        if (lines == null || lines.size() < MIN_LINES) {
            throw new AccountingExceptions.UnbalancedEntry("At least two journal lines are required");
        }
        BigDecimal totalDebit = BigDecimal.ZERO;
        BigDecimal totalCredit = BigDecimal.ZERO;
        for (PostingLine line : lines) {
            if (line.accountId() == null) {
                throw new AccountingExceptions.UnbalancedEntry("Each journal line must reference an account");
            }
            BigDecimal debit = money(line.debit());
            BigDecimal credit = money(line.credit());
            if ((debit.signum() > 0) == (credit.signum() > 0)) {
                throw new AccountingExceptions.UnbalancedEntry(
                        "Each journal line must contain either a debit or a credit, not both");
            }
            if (!repository.accountIsActive(line.accountId(), organizationId)) {
                throw new AccountingExceptions.InactiveAccount(line.accountId());
            }
            totalDebit = totalDebit.add(debit);
            totalCredit = totalCredit.add(credit);
        }
        if (totalDebit.compareTo(totalCredit) != 0 || totalDebit.signum() <= 0) {
            throw new AccountingExceptions.UnbalancedEntry(
                    "Journal entry debits (" + totalDebit + ") and credits (" + totalCredit + ") must balance and be positive");
        }
    }

    private String entryNo(String sourceType, Long sourceId) {
        if (sourceId != null && !"MANUAL".equals(sourceType)) {
            return sourceType + "-" + sourceId;
        }
        return "MANUAL-" + UUID.randomUUID();
    }

    private static String normalizeSource(String sourceType) {
        if (sourceType == null || sourceType.isBlank()) {
            throw new IllegalArgumentException("Journal source type must not be blank");
        }
        return sourceType.trim().toUpperCase(Locale.ROOT);
    }

    private static <T> T require(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException("Journal " + field + " must not be null");
        }
        return value;
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    /** Normalized posting request consumed by the engine (header + lines). */
    public record PostingRequest(
            Long organizationId,
            Long storeId,
            java.time.LocalDate entryDate,
            String sourceType,
            Long sourceId,
            String narration,
            List<PostingLine> lines
    ) { }

    /** Normalized posting line; exactly one of debit/credit must be positive. */
    public record PostingLine(
            Long accountId,
            BigDecimal debit,
            BigDecimal credit,
            Long partyId,
            Long costCenterId,
            String referenceNo,
            String narration
    ) { }
}
