package com.none.erp.accounting.application.service;

import com.none.erp.accounting.application.contract.LedgerPostingContract;
import com.none.erp.accounting.domain.enums.JournalEntryStatus;
import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.AccountingPeriod;
import com.none.erp.accounting.domain.model.JournalEntry;
import com.none.erp.accounting.domain.repository.AccountingPeriodRepository;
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
 *   <li>enforce the accounting-period guard: an entry date inside a CLOSED period is
 *       refused (LOCKED refused with a stronger message); an entry date with NO covering
 *       period is posted normally — locking is opt-in per organization,</li>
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

    /**
     * Source type of the year-end carry-forward entry. A posting with this source type whose
     * {@code sourceId} is exactly the covering period is the closing entry of that period and
     * is exempt from the CLOSED/LOCKED guard — the carry-forward must be able to post into the
     * period it is closing (engine idempotency on the source key keeps it single-shot).
     */
    public static final String SOURCE_YEAR_END_CLOSE = "YEAR_END_CLOSE";

    private final AccountingRepository repository;
    private final AccountingPeriodRepository periods;

    public JournalPostingEngine(AccountingRepository repository, AccountingPeriodRepository periods) {
        this.repository = repository;
        this.periods = periods;
    }

    /**
     * Validates and posts a balanced entry, returning the persisted aggregate.
     * Idempotent: if a POSTED entry already exists for the source, it is returned as-is
     * (checked BEFORE the period guard so re-deliveries of an already-posted event keep
     * converging on the winner even after the period was closed afterwards).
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

        enforcePeriodOpen(organizationId, request);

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

    /**
     * Period guard: refuses postings whose entry date falls inside a CLOSED or LOCKED
     * accounting period. No covering period row means the organization has not opted into
     * period locking and the posting proceeds. Because this is the single posting path, the
     * guard applies to manual journals, vouchers, PDC clearances, and event-driven postings
     * alike; for AFTER_COMMIT listeners the exception is caught by the listener and recorded
     * in ledger_failures instead of surfacing.
     *
     * <p>The sole exemption is the year-end carry-forward itself: a {@code YEAR_END_CLOSE}
     * posting whose {@code sourceId} is the id of the very period covering the entry date is
     * allowed into its CLOSED period (LOCKED included, so a retry after the lock still
     * converges on the idempotent winner). Without this exemption the close-year workflow
     * could never post the zeroing entry into the period it closes.</p>
     */
    private void enforcePeriodOpen(Long organizationId, PostingRequest request) {
        java.time.LocalDate entryDate = request.entryDate();
        if (entryDate == null) {
            return;
        }
        periods.findPeriodCovering(organizationId, entryDate).ifPresent(period -> {
            if (isOwnYearEndClose(period, request)) {
                return;
            }
            if (AccountingPeriod.STATUS_CLOSED.equals(period.getStatus())) {
                throw new AccountingExceptions.PeriodClosed(
                        "Accounting period " + period.getPeriodName() + " is CLOSED; postings with entry date "
                                + entryDate + " are refused. Reopen the period to post into it.");
            }
            if (AccountingPeriod.STATUS_LOCKED.equals(period.getStatus())) {
                throw new AccountingExceptions.PeriodClosed(
                        "Accounting period " + period.getPeriodName() + " is LOCKED; postings with entry date "
                                + entryDate + " are permanently refused.");
            }
        });
    }

    /** True when the request is the carry-forward entry that closes exactly this period. */
    private static boolean isOwnYearEndClose(AccountingPeriod period, PostingRequest request) {
        return SOURCE_YEAR_END_CLOSE.equals(request.sourceType()) && period.getId() != null
                && period.getId().equals(request.sourceId());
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
