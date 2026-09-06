package com.none.erp.bankrecon.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.bankrecon.application.dto.BankReconDto;
import com.none.erp.bankrecon.domain.exception.BankReconExceptions;
import com.none.erp.bankrecon.domain.model.BankStatement;
import com.none.erp.bankrecon.domain.model.BankStatementLine;
import com.none.erp.bankrecon.domain.repository.BankLedgerQueryRepository;
import com.none.erp.bankrecon.domain.repository.BankStatementLineRepository;
import com.none.erp.bankrecon.domain.repository.BankStatementRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.domain.type.ActionType;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Bank statement application service: import, listing, deletion, auto-match and
 * the reconciliation summary. Matching never posts to the ledger — it is a
 * reconciliation view over existing postings; only the explicit line-post
 * endpoint (see {@link BankStatementLineService#post}) creates ledger entries,
 * and it does so exclusively through the accounting-owned
 * {@code LedgerPostingContract}.
 *
 * <p><b>Auto-match sign convention</b>: a statement line with amount &gt; 0
 * (money into the bank) can only match a journal line whose DEBIT minus CREDIT
 * on the bank ledger account equals the amount; amount &lt; 0 matches a net
 * CREDIT of the same absolute value. Candidates must be POSTED entries on the
 * statement's bank account whose entry date falls within
 * {@code bankrecon.auto-match.window-days} (default 5) of the line's value
 * date; a non-blank line reference is matched against the journal entry number
 * or the journal line reference and wins over amount+date proximity alone.
 * Each journal line is consumed at most once per auto-match run.</p>
 */
@Service
public class BankStatementService {

    private static final String STATEMENT_ENTITY = "BANK_STATEMENT";

    private final BankStatementRepository statementRepository;
    private final BankStatementLineRepository lineRepository;
    private final BankLedgerQueryRepository ledgerQueryRepository;
    private final BankStatementCsvParser csvParser;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;
    private final int defaultMatchWindowDays;

    public BankStatementService(BankStatementRepository statementRepository,
                                BankStatementLineRepository lineRepository,
                                BankLedgerQueryRepository ledgerQueryRepository,
                                BankStatementCsvParser csvParser,
                                AuditLogWriter auditLogWriter,
                                ObjectMapper objectMapper,
                                @Value("${bankrecon.auto-match.window-days:5}") int defaultMatchWindowDays) {
        this.statementRepository = statementRepository;
        this.lineRepository = lineRepository;
        this.ledgerQueryRepository = ledgerQueryRepository;
        this.csvParser = csvParser;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
        this.defaultMatchWindowDays = defaultMatchWindowDays;
    }

    // ------------------------------------------------------------------ create / import

    @Transactional
    public BankReconDto.StatementDetailResponse create(BankReconDto.StatementCreateRequest request) {
        Long organizationId = requiredOrganizationId();
        return createStatement(organizationId, request.bankAccountId(), request.statementRef(),
                request.fromDate(), request.toDate(), request.lines());
    }

    /**
     * CSV import (multipart file, mirroring the weighing/product import pattern).
     * Columns: date,description,reference,amount; header-less with a flexible
     * parser. Errored rows are skipped and reported, not fatal.
     */
    @Transactional
    public BankReconDto.ImportResponse importStatement(MultipartFile file, Long bankAccountId,
                                                       String statementRef, LocalDate fromDate,
                                                       LocalDate toDate) {
        Long organizationId = requiredOrganizationId();
        String csv = readCsv(file);
        List<BankStatementCsvParser.ParsedRow> rows = csvParser.parse(csv);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Import file contains no data rows");
        }

        List<BankReconDto.RowError> errors = new ArrayList<>();
        List<BankReconDto.LineInput> importedLines = new ArrayList<>();
        for (BankStatementCsvParser.ParsedRow row : rows) {
            if (row.error() != null) {
                errors.add(new BankReconDto.RowError(row.rowNumber(), row.error()));
            } else {
                importedLines.add(new BankReconDto.LineInput(row.rowNumber(), row.valueDate(),
                        row.description(), row.referenceNo(), row.amount()));
            }
        }
        if (importedLines.isEmpty()) {
            throw new IllegalArgumentException("Import file contains no valid data rows");
        }

        createStatement(organizationId, bankAccountId, statementRef, fromDate, toDate, importedLines);
        return new BankReconDto.ImportResponse(rows.size(), importedLines.size(), errors.size(),
                List.copyOf(errors));
    }

    // ------------------------------------------------------------------ reads

    @Transactional(readOnly = true)
    public PageResponse<BankReconDto.StatementResponse> list(String status, Long bankAccountId,
                                                             int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();
        String normalizedStatus = normalizeStatus(status);

        long totalElements = statementRepository.countByFilter(organizationId, normalizedStatus, bankAccountId);
        List<BankReconDto.StatementResponse> content = statementRepository
                .findByFilter(organizationId, normalizedStatus, bankAccountId, size, page * size)
                .stream()
                .map(BankStatementService::toStatementResponse)
                .toList();
        return PageResponse.of(content, page, size, totalElements);
    }

    @Transactional(readOnly = true)
    public BankReconDto.StatementDetailResponse get(Long id) {
        Long organizationId = effectiveOrganizationId();
        BankReconDto.StatementResponse statement = statementRepository.findHeaderById(id, organizationId)
                .map(BankStatementService::toStatementResponse)
                .orElseThrow(() -> new BankReconExceptions.NotFound(id));
        List<BankReconDto.LineResponse> lines = lineRepository
                .findByStatementId(id, organizationId).stream()
                .sorted(Comparator.comparing(BankStatementLine::getLineNo))
                .map(BankStatementService::toLineResponse)
                .toList();
        return new BankReconDto.StatementDetailResponse(statement, lines);
    }

    @Transactional(readOnly = true)
    public PageResponse<BankReconDto.LineResponse> unmatched(Long id, int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();
        // Throw a 404 when the statement does not exist for this organization.
        statementRepository.findHeaderById(id, organizationId)
                .orElseThrow(() -> new BankReconExceptions.NotFound(id));

        List<BankReconDto.LineResponse> unmatched = lineRepository
                .findByStatementId(id, organizationId).stream()
                .filter(line -> BankStatementLine.MATCH_UNMATCHED.equals(line.getMatchStatus()))
                .sorted(Comparator.comparing(BankStatementLine::getLineNo))
                .map(BankStatementService::toLineResponse)
                .toList();
        int from = Math.min(page * size, unmatched.size());
        int to = Math.min(from + size, unmatched.size());
        return PageResponse.of(unmatched.subList(from, to), page, size, unmatched.size());
    }

    // ------------------------------------------------------------------ lifecycle

    /**
     * Deletes a statement. Allowed only while OPEN and only when every line is
     * still UNMATCHED (matched/ignored lines indicate reconciliation work that
     * must not be silently discarded).
     */
    @Transactional
    public void delete(Long id, Long expectedVersion) {
        Long organizationId = requiredOrganizationId();
        BankStatement statement = statementRepository.findById(id, organizationId)
                .orElseThrow(() -> new BankReconExceptions.NotFound(id));

        if (!statement.isOpen()) {
            throw new BankReconExceptions.InvalidState(
                    "Only OPEN statements can be deleted; statement " + id + " is " + statement.getStatus());
        }
        boolean hasNonUnmatchedLines = lineRepository.findByStatementId(id, organizationId).stream()
                .anyMatch(line -> !BankStatementLine.MATCH_UNMATCHED.equals(line.getMatchStatus()));
        if (hasNonUnmatchedLines) {
            throw new BankReconExceptions.InvalidState(
                    "Statement " + id + " has matched or ignored lines and cannot be deleted");
        }

        String beforeJson = toStatementAuditJson(statement);
        if (!statementRepository.deleteById(id, organizationId, expectedVersion)) {
            throw new BankReconExceptions.VersionConflict(id);
        }
        auditLogWriter.write(organizationId, currentUserId(), STATEMENT_ENTITY, id,
                ActionType.DELETE.name(), beforeJson, null);
    }

    /**
     * Marks the statement RECONCILED. Intentionally not gated on every line being
     * matched: ignored lines and residual unmatched lines are a normal end state
     * recorded in the summary.
     */
    @Transactional
    public BankReconDto.StatementResponse reconcile(Long id, Long expectedVersion) {
        Long organizationId = requiredOrganizationId();
        BankStatement statement = statementRepository.findById(id, organizationId)
                .orElseThrow(() -> new BankReconExceptions.NotFound(id));
        String beforeJson = toStatementAuditJson(statement);
        BankStatement saved = statementRepository
                .updateStatus(id, organizationId, BankStatement.STATUS_RECONCILED, currentUserId(), expectedVersion)
                .orElseThrow(() -> new BankReconExceptions.VersionConflict(id));
        auditLogWriter.write(organizationId, currentUserId(), STATEMENT_ENTITY, id,
                ActionType.COMPLETE.name(), beforeJson, toStatementAuditJson(saved));
        return statementRepository.findHeaderById(id, organizationId)
                .map(BankStatementService::toStatementResponse)
                .orElseThrow(() -> new BankReconExceptions.NotFound(id));
    }

    // ------------------------------------------------------------------ auto-match

    /**
     * Auto-matches UNMATCHED lines against posted bank-ledger journal lines.
     * No posting happens here (matching is a reconciliation view, not a
     * posting); see the class Javadoc for the candidate rules.
     */
    @Transactional
    public BankReconDto.AutoMatchResponse autoMatch(Long statementId) {
        Long organizationId = requiredOrganizationId();
        BankStatement statement = statementRepository.findById(statementId, organizationId)
                .orElseThrow(() -> new BankReconExceptions.NotFound(statementId));
        if (!statement.isOpen()) {
            throw new BankReconExceptions.InvalidState(
                    "Only OPEN statements can be auto-matched; statement " + statementId
                            + " is " + statement.getStatus());
        }

        List<BankStatementLine> unmatched = lineRepository
                .findByStatementId(statementId, organizationId).stream()
                .filter(line -> BankStatementLine.MATCH_UNMATCHED.equals(line.getMatchStatus()))
                .sorted(Comparator.comparing(BankStatementLine::getLineNo))
                .toList();
        if (unmatched.isEmpty()) {
            return new BankReconDto.AutoMatchResponse(statementId, 0, 0);
        }

        LocalDate windowFrom = unmatched.stream().map(BankStatementLine::getValueDate).min(LocalDate::compareTo)
                .orElseThrow().minusDays(defaultMatchWindowDays);
        LocalDate windowTo = unmatched.stream().map(BankStatementLine::getValueDate).max(LocalDate::compareTo)
                .orElseThrow().plusDays(defaultMatchWindowDays);
        List<BankLedgerQueryRepository.JournalCandidate> candidates =
                ledgerQueryRepository.findPostedBankCandidates(organizationId, statement.getBankAccountId(),
                        windowFrom, windowTo);

        Set<Long> usedJournalLineIds = new HashSet<>();
        int matched = 0;
        for (BankStatementLine line : unmatched) {
            BankLedgerQueryRepository.JournalCandidate candidate =
                    pickCandidate(line, candidates, usedJournalLineIds);
            if (candidate == null) {
                continue;
            }
            usedJournalLineIds.add(candidate.journalLineId());
            lineRepository.updateMatch(line.getId(), organizationId, BankStatementLine.TYPE_AUTO,
                            candidate.journalEntryId(), currentUserId(), line.getVersion())
                    .orElseThrow(() -> new BankReconExceptions.VersionConflict(line.getId()));
            matched++;
        }

        auditLogWriter.write(organizationId, currentUserId(), STATEMENT_ENTITY, statementId,
                ActionType.UPDATE.name(), null,
                toAuditJson(Map.of("autoMatch", Map.of("matched", matched,
                        "unmatchedRemaining", unmatched.size() - matched))));
        return new BankReconDto.AutoMatchResponse(statementId, matched, unmatched.size() - matched);
    }

    // ------------------------------------------------------------------ summary

    /** Statement-level reconciliation position: counts and totals by match status. */
    @Transactional(readOnly = true)
    public BankReconDto.StatementSummaryResponse summary(Long id) {
        Long organizationId = effectiveOrganizationId();
        BankStatementRepository.StatementRow header = statementRepository
                .findHeaderById(id, organizationId)
                .orElseThrow(() -> new BankReconExceptions.NotFound(id));
        List<BankStatementLine> lines = lineRepository.findByStatementId(id, organizationId);

        long matched = 0;
        long unmatched = 0;
        long ignored = 0;
        BigDecimal matchedIn = BigDecimal.ZERO;
        BigDecimal matchedOut = BigDecimal.ZERO;
        BigDecimal unmatchedIn = BigDecimal.ZERO;
        BigDecimal unmatchedOut = BigDecimal.ZERO;
        for (BankStatementLine line : lines) {
            boolean moneyIn = line.isMoneyIn();
            BigDecimal magnitude = line.getAmount().abs();
            switch (line.getMatchStatus()) {
                case BankStatementLine.MATCH_MATCHED -> {
                    matched++;
                    if (moneyIn) {
                        matchedIn = matchedIn.add(magnitude);
                    } else {
                        matchedOut = matchedOut.add(magnitude);
                    }
                }
                case BankStatementLine.MATCH_UNMATCHED -> {
                    unmatched++;
                    if (moneyIn) {
                        unmatchedIn = unmatchedIn.add(magnitude);
                    } else {
                        unmatchedOut = unmatchedOut.add(magnitude);
                    }
                }
                default -> ignored++;
            }
        }

        return new BankReconDto.StatementSummaryResponse(header.id(), header.statementRef(),
                header.bankAccountId(), header.bankAccountName(), header.status(),
                lines.size(), matched, unmatched, ignored,
                matchedIn, matchedOut, unmatchedIn, unmatchedOut);
    }

    // ------------------------------------------------------------------ internals

    private BankReconDto.StatementDetailResponse createStatement(Long organizationId, Long bankAccountId,
                                                                 String statementRef, LocalDate fromDate,
                                                                 LocalDate toDate,
                                                                 List<BankReconDto.LineInput> lines) {
        validateLineAmounts(lines);
        String ref = statementRef.trim();
        if (statementRepository.existsByStatementRef(organizationId, ref)) {
            throw new BankReconExceptions.InvalidState(
                    "A statement with reference '" + ref + "' already exists for this organization");
        }

        List<BankReconDto.LineInput> sortedLines = lines.stream()
                .sorted(Comparator.comparing(BankReconDto.LineInput::lineNo))
                .toList();
        LocalDate effectiveFrom = fromDate != null ? fromDate
                : sortedLines.get(0).valueDate();
        LocalDate effectiveTo = toDate != null ? toDate
                : sortedLines.stream().map(BankReconDto.LineInput::valueDate).max(LocalDate::compareTo).orElseThrow();

        BankStatement statement = new BankStatement(
                null, organizationId, bankAccountId, ref, effectiveFrom, effectiveTo,
                currentUserId(), OffsetDateTime.now(), BankStatement.STATUS_OPEN, 0L,
                currentUserId(), currentUserId(), OffsetDateTime.now(), OffsetDateTime.now());
        BankStatement saved = statementRepository.insert(statement);

        List<BankStatementLine> lineModels = sortedLines.stream()
                .map(line -> new BankStatementLine(
                        null, organizationId, saved.getId(), line.lineNo(), line.valueDate(),
                        line.description(), emptyToNull(line.referenceNo()), line.amount(),
                        BankStatementLine.MATCH_UNMATCHED, null, null, null, null, null,
                        0L, currentUserId(), currentUserId(), OffsetDateTime.now(), OffsetDateTime.now()))
                .toList();
        lineRepository.insertAll(organizationId, saved.getId(), lineModels);

        auditLogWriter.write(organizationId, currentUserId(), STATEMENT_ENTITY, saved.getId(),
                ActionType.CREATE.name(), null, toStatementAuditJson(saved));

        return get(saved.getId());
    }

    private void validateLineAmounts(List<BankReconDto.LineInput> lines) {
        Set<Integer> seenLineNos = new HashSet<>();
        for (BankReconDto.LineInput line : lines) {
            if (line.amount().signum() == 0) {
                throw new IllegalArgumentException(
                        "Line " + line.lineNo() + ": amount must not be zero");
            }
            if (!seenLineNos.add(line.lineNo())) {
                throw new IllegalArgumentException("Duplicate line number: " + line.lineNo());
            }
        }
    }

    /**
     * Candidate selection for one line: signed amount must equal the line amount
     * (bank ledger convention: debit - credit on the bank account), the journal
     * entry date must be within the match window of the value date, and a
     * non-blank line reference wins over amount+date alone (nearest date, then
     * lowest entry/line id). Each journal line is consumed at most once per run.
     */
    private BankLedgerQueryRepository.JournalCandidate pickCandidate(
            BankStatementLine line, List<BankLedgerQueryRepository.JournalCandidate> candidates,
            Set<Long> usedJournalLineIds) {
        BankLedgerQueryRepository.JournalCandidate bestReferenceMatch = null;
        BankLedgerQueryRepository.JournalCandidate bestAmountMatch = null;
        for (BankLedgerQueryRepository.JournalCandidate candidate : candidates) {
            if (usedJournalLineIds.contains(candidate.journalLineId())) {
                continue;
            }
            if (candidate.signedAmount().compareTo(line.getAmount()) != 0) {
                continue;
            }
            long dayGap = Math.abs(ChronoUnit.DAYS.between(line.getValueDate(), candidate.entryDate()));
            if (dayGap > defaultMatchWindowDays) {
                continue;
            }
            boolean referenceMatch = referenceMatches(line.getReferenceNo(), candidate);
            if (referenceMatch) {
                if (isBetter(candidate, bestReferenceMatch, line.getValueDate())) {
                    bestReferenceMatch = candidate;
                }
            } else if (isBetter(candidate, bestAmountMatch, line.getValueDate())) {
                bestAmountMatch = candidate;
            }
        }
        return bestReferenceMatch != null ? bestReferenceMatch : bestAmountMatch;
    }

    /** A non-blank statement reference matches the entry number or the journal line reference. */
    private boolean referenceMatches(String referenceNo,
                                     BankLedgerQueryRepository.JournalCandidate candidate) {
        if (referenceNo == null || referenceNo.isBlank()) {
            return false;
        }
        String reference = referenceNo.trim();
        return (candidate.entryNo() != null && candidate.entryNo().equalsIgnoreCase(reference))
                || (candidate.referenceNo() != null && candidate.referenceNo().equalsIgnoreCase(reference));
    }

    /** Preference: nearest date, then lowest journal entry id, then lowest journal line id. */
    private boolean isBetter(BankLedgerQueryRepository.JournalCandidate candidate,
                             BankLedgerQueryRepository.JournalCandidate best, LocalDate valueDate) {
        if (best == null) {
            return true;
        }
        long candidateGap = Math.abs(ChronoUnit.DAYS.between(valueDate, candidate.entryDate()));
        long bestGap = Math.abs(ChronoUnit.DAYS.between(valueDate, best.entryDate()));
        if (candidateGap != bestGap) {
            return candidateGap < bestGap;
        }
        int byEntry = Long.compare(candidate.journalEntryId(), best.journalEntryId());
        if (byEntry != 0) {
            return byEntry < 0;
        }
        return candidate.journalLineId() < best.journalLineId();
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalized = status.trim().toUpperCase();
        if (!BankStatement.STATUS_OPEN.equals(normalized)
                && !BankStatement.STATUS_RECONCILED.equals(normalized)) {
            throw new IllegalArgumentException("Unknown statement status filter: " + status);
        }
        return normalized;
    }

    private String readCsv(MultipartFile file) {
        try {
            return new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException("Unable to read statement import file", exception);
        }
    }

    private String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static BankReconDto.StatementResponse toStatementResponse(
            BankStatementRepository.StatementRow row) {
        return new BankReconDto.StatementResponse(row.id(), row.organizationId(), row.bankAccountId(),
                row.bankAccountName(), row.statementRef(), row.fromDate(), row.toDate(), row.status(),
                row.importedBy(), row.importedAt(), row.version(), row.createdAt(), row.updatedAt());
    }

    private static BankReconDto.LineResponse toLineResponse(BankStatementLine line) {
        return new BankReconDto.LineResponse(line.getId(), line.getStatementId(),
                line.getOrganizationId(), line.getLineNo(), line.getValueDate(), line.getDescription(),
                line.getReferenceNo(), line.getAmount(), line.getMatchStatus(), line.getMatchType(),
                line.getMatchedJournalEntryId(), line.getPostedJournalEntryId(), line.getMatchedAt(),
                line.getVersion(), line.getCreatedAt(), line.getUpdatedAt());
    }

    private String toStatementAuditJson(BankStatement statement) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", statement.getId());
        snapshot.put("bankAccountId", statement.getBankAccountId());
        snapshot.put("statementRef", statement.getStatementRef());
        snapshot.put("fromDate", statement.getFromDate() == null ? null : statement.getFromDate().toString());
        snapshot.put("toDate", statement.getToDate() == null ? null : statement.getToDate().toString());
        snapshot.put("status", statement.getStatus());
        snapshot.put("version", statement.getVersion());
        return serializeAuditSnapshot(snapshot);
    }

    private String toAuditJson(Map<String, Object> snapshot) {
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

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }
}
