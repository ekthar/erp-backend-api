package com.none.erp.bankrecon.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.accounting.application.contract.LedgerPostingContract;
import com.none.erp.bankrecon.application.dto.BankReconDto;
import com.none.erp.bankrecon.domain.exception.BankReconExceptions;
import com.none.erp.bankrecon.domain.model.BankStatement;
import com.none.erp.bankrecon.domain.model.BankStatementLine;
import com.none.erp.bankrecon.domain.repository.BankLedgerQueryRepository;
import com.none.erp.bankrecon.domain.repository.BankStatementLineRepository;
import com.none.erp.bankrecon.domain.repository.BankStatementRepository;
import com.none.erp.shared.domain.type.ActionType;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Statement line application service: manual matching, unmatching, ignore
 * flags and posting of unmatched charge/interest lines.
 *
 * <p><b>Posting direction convention</b> (bank asset sign convention, aligned
 * with the system's payment/PDC postings): a line with amount &gt; 0 is money
 * INTO the bank and is posted as DEBIT bank account / CREDIT counter ledger
 * (e.g. interest income); a line with amount &lt; 0 is money OUT of the bank
 * and is posted as DEBIT counter ledger / CREDIT bank account (e.g. bank
 * charges). Posting goes exclusively through the accounting-owned
 * {@link LedgerPostingContract} with sourceType {@code BANK_RECON_LINE} and
 * sourceId = line id, which makes it idempotent; the line then becomes MATCHED
 * with match_type POSTED.</p>
 */
@Service
public class BankStatementLineService {

    private static final String LINE_ENTITY = "BANK_STATEMENT_LINE";
    private static final String SOURCE_TYPE_BANK_RECON_LINE = "BANK_RECON_LINE";

    private final BankStatementRepository statementRepository;
    private final BankStatementLineRepository lineRepository;
    private final BankLedgerQueryRepository ledgerQueryRepository;
    private final LedgerPostingContract ledgerPostingContract;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public BankStatementLineService(BankStatementRepository statementRepository,
                                    BankStatementLineRepository lineRepository,
                                    BankLedgerQueryRepository ledgerQueryRepository,
                                    LedgerPostingContract ledgerPostingContract,
                                    AuditLogWriter auditLogWriter,
                                    ObjectMapper objectMapper) {
        this.statementRepository = statementRepository;
        this.lineRepository = lineRepository;
        this.ledgerQueryRepository = ledgerQueryRepository;
        this.ledgerPostingContract = ledgerPostingContract;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    // ------------------------------------------------------------------ manual match

    /** Matches an UNMATCHED line to an existing POSTED journal entry on the bank account. */
    @Transactional
    public BankReconDto.LineResponse match(Long lineId, BankReconDto.MatchRequest request) {
        Long organizationId = requiredOrganizationId();
        BankStatementLine line = loadLine(lineId, organizationId);
        BankStatement statement = loadStatement(line.getStatementId(), organizationId);
        requireOpen(statement);

        if (!BankStatementLine.MATCH_UNMATCHED.equals(line.getMatchStatus())) {
            throw new BankReconExceptions.InvalidState(
                    "Only UNMATCHED lines can be matched; line " + lineId + " is " + line.getMatchStatus());
        }

        BankLedgerQueryRepository.BankLedgerEntry entry = ledgerQueryRepository
                .findBankLedgerEntry(organizationId, request.journalEntryId(), statement.getBankAccountId())
                .orElseThrow(() -> new BankReconExceptions.NotFound(
                        "Journal entry not found for this organization: " + request.journalEntryId()));
        if (!"POSTED".equals(entry.status())) {
            throw new BankReconExceptions.InvalidState(
                    "Journal entry " + request.journalEntryId() + " is not POSTED (status "
                            + entry.status() + ") and cannot be matched");
        }
        if (!entry.hasBankLine()) {
            throw new BankReconExceptions.InvalidState(
                    "Journal entry " + request.journalEntryId()
                            + " has no line on bank account " + statement.getBankAccountId());
        }

        BankStatementLine saved = lineRepository.updateMatch(lineId, organizationId,
                        BankStatementLine.TYPE_MANUAL, request.journalEntryId(), currentUserId(),
                        request.expectedVersion())
                .orElseThrow(() -> new BankReconExceptions.VersionConflict(lineId));

        auditLogWriter.write(organizationId, currentUserId(), LINE_ENTITY, lineId,
                ActionType.UPDATE.name(), toLineAuditJson(line), toLineAuditJson(saved));
        return toResponse(saved);
    }

    /** Clears a manual or auto match. POSTED lines cannot be unmatched (they created a real entry). */
    @Transactional
    public BankReconDto.LineResponse unmatch(Long lineId, Long expectedVersion) {
        Long organizationId = requiredOrganizationId();
        BankStatementLine line = loadLine(lineId, organizationId);
        BankStatement statement = loadStatement(line.getStatementId(), organizationId);
        requireOpen(statement);

        if (!BankStatementLine.MATCH_MATCHED.equals(line.getMatchStatus())) {
            throw new BankReconExceptions.InvalidState(
                    "Only MATCHED lines can be unmatched; line " + lineId + " is " + line.getMatchStatus());
        }
        if (BankStatementLine.TYPE_POSTED.equals(line.getMatchType())) {
            throw new BankReconExceptions.InvalidState(
                    "Line " + lineId + " was posted from the reconciliation itself and cannot be unmatched");
        }

        BankStatementLine saved = lineRepository.clearMatch(lineId, organizationId, currentUserId(),
                        expectedVersion)
                .orElseThrow(() -> new BankReconExceptions.VersionConflict(lineId));

        auditLogWriter.write(organizationId, currentUserId(), LINE_ENTITY, lineId,
                ActionType.UPDATE.name(), toLineAuditJson(line), toLineAuditJson(saved));
        return toResponse(saved);
    }

    // ------------------------------------------------------------------ ignore

    @Transactional
    public BankReconDto.LineResponse ignore(Long lineId, Long expectedVersion) {
        return transitionStatus(lineId, expectedVersion,
                BankStatementLine.MATCH_IGNORED, BankStatementLine.MATCH_UNMATCHED,
                ActionType.DEACTIVATE);
    }

    @Transactional
    public BankReconDto.LineResponse unignore(Long lineId, Long expectedVersion) {
        return transitionStatus(lineId, expectedVersion,
                BankStatementLine.MATCH_UNMATCHED, BankStatementLine.MATCH_IGNORED,
                ActionType.ACTIVATE);
    }

    private BankReconDto.LineResponse transitionStatus(Long lineId, Long expectedVersion,
                                                       String targetStatus, String requiredStatus,
                                                       ActionType action) {
        Long organizationId = requiredOrganizationId();
        BankStatementLine line = loadLine(lineId, organizationId);
        BankStatement statement = loadStatement(line.getStatementId(), organizationId);
        requireOpen(statement);

        if (!requiredStatus.equals(line.getMatchStatus())) {
            throw new BankReconExceptions.InvalidState(
                    "Only " + requiredStatus + " lines can become " + targetStatus
                            + "; line " + lineId + " is " + line.getMatchStatus());
        }

        BankStatementLine saved = lineRepository.updateStatus(lineId, organizationId, targetStatus,
                        currentUserId(), expectedVersion)
                .orElseThrow(() -> new BankReconExceptions.VersionConflict(lineId));

        auditLogWriter.write(organizationId, currentUserId(), LINE_ENTITY, lineId,
                action.name(), toLineAuditJson(line), toLineAuditJson(saved));
        return toResponse(saved);
    }

    // ------------------------------------------------------------------ unmatched posting

    /**
     * Posts an UNMATCHED line to the ledger via the accounting posting contract
     * (sourceType BANK_RECON_LINE, sourceId = line id — idempotent). Money-in
     * lines debit the bank and credit the counter account (interest), money-out
     * lines debit the counter and credit the bank (charges). On success the line
     * becomes MATCHED / POSTED.
     */
    @Transactional
    public BankReconDto.LineResponse post(Long lineId, BankReconDto.PostRequest request) {
        Long organizationId = requiredOrganizationId();
        BankStatementLine line = loadLine(lineId, organizationId);
        BankStatement statement = loadStatement(line.getStatementId(), organizationId);
        requireOpen(statement);

        if (line.getPostedJournalEntryId() != null) {
            // Idempotent: the ledger entry already exists; never post twice.
            return toResponse(line);
        }
        if (!BankStatementLine.MATCH_UNMATCHED.equals(line.getMatchStatus())) {
            throw new BankReconExceptions.InvalidState(
                    "Only UNMATCHED lines can be posted; line " + lineId + " is " + line.getMatchStatus());
        }

        boolean moneyIn = line.isMoneyIn();
        BigDecimal magnitude = line.getAmount().abs();
        String narration = request.narration() == null || request.narration().isBlank()
                ? defaultNarration(statement, line)
                : request.narration().trim();

        LedgerPostingContract.LedgerPostingCommand command = new LedgerPostingContract.LedgerPostingCommand(
                organizationId,
                null,
                line.getValueDate(),
                SOURCE_TYPE_BANK_RECON_LINE,
                line.getId(),
                narration,
                List.of(
                        // money in: debit bank, credit counter; money out: debit counter, credit bank
                        new LedgerPostingContract.LedgerLine(
                                statement.getBankAccountId(),
                                moneyIn ? magnitude : BigDecimal.ZERO,
                                moneyIn ? BigDecimal.ZERO : magnitude,
                                null, null, line.getReferenceNo(), narration),
                        new LedgerPostingContract.LedgerLine(
                                request.accountId(),
                                moneyIn ? BigDecimal.ZERO : magnitude,
                                moneyIn ? magnitude : BigDecimal.ZERO,
                                null, null, line.getReferenceNo(), narration)));
        Long journalEntryId = ledgerPostingContract.postBalancedEntry(command);

        BankStatementLine saved = lineRepository.markPosted(lineId, organizationId, journalEntryId,
                        currentUserId(), request.expectedVersion())
                .orElseThrow(() -> new BankReconExceptions.VersionConflict(lineId));

        auditLogWriter.write(organizationId, currentUserId(), LINE_ENTITY, lineId,
                ActionType.ADJUST.name(), toLineAuditJson(line), toLineAuditJson(saved));
        return toResponse(saved);
    }

    // ------------------------------------------------------------------ internals

    private BankStatementLine loadLine(Long lineId, Long organizationId) {
        return lineRepository.findById(lineId, organizationId)
                .orElseThrow(() -> new BankReconExceptions.NotFound(lineId));
    }

    private BankStatement loadStatement(Long statementId, Long organizationId) {
        return statementRepository.findById(statementId, organizationId)
                .orElseThrow(() -> new BankReconExceptions.NotFound(statementId));
    }

    private void requireOpen(BankStatement statement) {
        if (!statement.isOpen()) {
            throw new BankReconExceptions.InvalidState(
                    "Statement " + statement.getId() + " is " + statement.getStatus()
                            + " and no longer accepts line changes");
        }
    }

    private String defaultNarration(BankStatement statement, BankStatementLine line) {
        StringBuilder narration = new StringBuilder("Bank statement ")
                .append(statement.getStatementRef())
                .append(" line ").append(line.getLineNo());
        if (line.getDescription() != null && !line.getDescription().isBlank()) {
            narration.append(": ").append(line.getDescription().trim());
        }
        return narration.toString();
    }

    private static BankReconDto.LineResponse toResponse(BankStatementLine line) {
        return new BankReconDto.LineResponse(line.getId(), line.getStatementId(),
                line.getOrganizationId(), line.getLineNo(), line.getValueDate(), line.getDescription(),
                line.getReferenceNo(), line.getAmount(), line.getMatchStatus(), line.getMatchType(),
                line.getMatchedJournalEntryId(), line.getPostedJournalEntryId(), line.getMatchedAt(),
                line.getVersion(), line.getCreatedAt(), line.getUpdatedAt());
    }

    private String toLineAuditJson(BankStatementLine line) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", line.getId());
        snapshot.put("statementId", line.getStatementId());
        snapshot.put("lineNo", line.getLineNo());
        snapshot.put("valueDate", line.getValueDate() == null ? null : line.getValueDate().toString());
        snapshot.put("referenceNo", line.getReferenceNo());
        snapshot.put("amount", line.getAmount());
        snapshot.put("matchStatus", line.getMatchStatus());
        snapshot.put("matchType", line.getMatchType());
        snapshot.put("matchedJournalEntryId", line.getMatchedJournalEntryId());
        snapshot.put("postedJournalEntryId", line.getPostedJournalEntryId());
        snapshot.put("version", line.getVersion());
        return serializeAuditSnapshot(snapshot);
    }

    private String serializeAuditSnapshot(Map<String, Object> snapshot) {
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize bank reconciliation audit snapshot", exception);
        }
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }
}
