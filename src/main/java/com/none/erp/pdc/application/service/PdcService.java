package com.none.erp.pdc.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.accounting.application.contract.LedgerPostingContract;
import com.none.erp.pdc.application.dto.PdcDto;
import com.none.erp.pdc.domain.exception.PdcExceptions;
import com.none.erp.pdc.domain.model.PdcCheque;
import com.none.erp.pdc.domain.model.PdcDayLimit;
import com.none.erp.pdc.domain.repository.PdcChequeRepository;
import com.none.erp.pdc.domain.repository.PdcDayLimitRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.domain.type.ActionType;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * PDC (post-dated cheque) application service. Cheque lifecycle and per-day payment
 * limits live here; ledger postings go exclusively through the accounting-owned
 * {@link LedgerPostingContract} (never into accounting tables).
 */
@Service
public class PdcService {

    private static final String ENTITY_TYPE = "PDC_CHEQUE";

    private static final Set<String> CLEAR_TARGET_STATUSES = Set.of(
            PdcCheque.STATUS_CLEARED, PdcCheque.STATUS_NOT_CLEARED, PdcCheque.STATUS_BOUNCED);
    private static final Set<String> FILTER_STATUSES = Set.of(
            PdcCheque.STATUS_PENDING, PdcCheque.STATUS_CLEARED,
            PdcCheque.STATUS_NOT_CLEARED, PdcCheque.STATUS_BOUNCED);

    private final PdcChequeRepository chequeRepository;
    private final PdcDayLimitRepository dayLimitRepository;
    private final LedgerPostingContract ledgerPostingContract;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public PdcService(PdcChequeRepository chequeRepository,
                      PdcDayLimitRepository dayLimitRepository,
                      LedgerPostingContract ledgerPostingContract,
                      AuditLogWriter auditLogWriter,
                      ObjectMapper objectMapper) {
        this.chequeRepository = chequeRepository;
        this.dayLimitRepository = dayLimitRepository;
        this.ledgerPostingContract = ledgerPostingContract;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    // ------------------------------------------------------------------ receipts

    @Transactional
    public PdcDto.ChequeResponse createReceipt(PdcDto.ChequeRequest request) {
        return create(PdcCheque.DIRECTION_RECEIPT, request);
    }

    @Transactional
    public PdcDto.ChequeResponse createPayment(PdcDto.ChequeRequest request) {
        return create(PdcCheque.DIRECTION_PAYMENT, request);
    }

    // ------------------------------------------------------------------ payments

    @Transactional
    public PdcDto.ChequeResponse updateReceipt(Long id, PdcDto.ChequeUpdateRequest request) {
        return update(id, PdcCheque.DIRECTION_RECEIPT, request);
    }

    @Transactional
    public PdcDto.ChequeResponse updatePayment(Long id, PdcDto.ChequeUpdateRequest request) {
        return update(id, PdcCheque.DIRECTION_PAYMENT, request);
    }

    @Transactional(readOnly = true)
    public PdcDto.ChequeResponse getReceipt(Long id) {
        return get(id, PdcCheque.DIRECTION_RECEIPT);
    }

    @Transactional(readOnly = true)
    public PdcDto.ChequeResponse getPayment(Long id) {
        return get(id, PdcCheque.DIRECTION_PAYMENT);
    }

    @Transactional(readOnly = true)
    public PageResponse<PdcDto.ChequeResponse> listReceipts(String status, Long bankAccountId,
                                                            LocalDate fromDate, LocalDate toDate,
                                                            int page, int size) {
        return list(PdcCheque.DIRECTION_RECEIPT, status, bankAccountId, fromDate, toDate, page, size);
    }

    @Transactional(readOnly = true)
    public PageResponse<PdcDto.ChequeResponse> listPayments(String status, Long bankAccountId,
                                                            LocalDate fromDate, LocalDate toDate,
                                                            int page, int size) {
        return list(PdcCheque.DIRECTION_PAYMENT, status, bankAccountId, fromDate, toDate, page, size);
    }

    // ------------------------------------------------------------------ lifecycle

    /**
     * Applies a lifecycle transition. CLEARED posts the clearing entry, BOUNCED posts
     * the reversal entry, NOT_CLEARED changes status only (no posting, by design — the
     * cheque is neither honoured nor returned; it stays with the bank in limbo).
     */
    @Transactional
    public PdcDto.ChequeResponse clear(Long id, PdcDto.ClearRequest request) {
        Long organizationId = requiredOrganizationId();
        PdcCheque cheque = chequeRepository.findById(id, organizationId)
                .orElseThrow(() -> new PdcExceptions.NotFound(id));

        if (!PdcCheque.STATUS_PENDING.equals(cheque.getStatus())) {
            throw new PdcExceptions.InvalidState(
                    "Only PENDING cheques can be cleared, bounced or marked not cleared; cheque "
                            + id + " is " + cheque.getStatus());
        }
        String targetStatus = request.status();
        if (!CLEAR_TARGET_STATUSES.contains(targetStatus)) {
            throw new IllegalArgumentException("Unknown clear status: " + targetStatus);
        }

        Long journalEntryId = null;
        OffsetDateTime clearedAt = null;
        String narration = defaultNarration(cheque, request.narration());
        if (PdcCheque.STATUS_CLEARED.equals(targetStatus)) {
            journalEntryId = postClearing(cheque, narration);
            clearedAt = OffsetDateTime.now();
        } else if (PdcCheque.STATUS_BOUNCED.equals(targetStatus)) {
            journalEntryId = postBounce(cheque, narration);
        }

        PdcCheque saved = chequeRepository.updateStatus(id, organizationId, targetStatus, narration,
                        journalEntryId, clearedAt, currentUserId(), request.expectedVersion())
                .orElseThrow(() -> new PdcExceptions.VersionConflict(id));

        auditLogWriter.write(organizationId, currentUserId(), ENTITY_TYPE, id,
                PdcCheque.STATUS_CLEARED.equals(targetStatus) ? ActionType.COMPLETE.name()
                        : PdcCheque.STATUS_BOUNCED.equals(targetStatus) ? ActionType.REVERSE.name()
                        : ActionType.UPDATE.name(),
                toAuditJson(cheque), toAuditJson(saved));

        return enriched(id, organizationId);
    }

    /**
     * Resubmits a bounced cheque as a NEW pending cheque linked back through
     * {@code resubmissionOfId}. Allowed only from BOUNCED; the bounced original is kept
     * for the audit trail. Day limits apply to the new payment cheque like any other.
     */
    @Transactional
    public PdcDto.ChequeResponse resubmit(Long id, PdcDto.ResubmitRequest request) {
        Long organizationId = requiredOrganizationId();
        PdcCheque original = chequeRepository.findById(id, organizationId)
                .orElseThrow(() -> new PdcExceptions.NotFound(id));

        if (!PdcCheque.STATUS_BOUNCED.equals(original.getStatus())) {
            throw new PdcExceptions.InvalidState(
                    "Only BOUNCED cheques can be resubmitted; cheque " + id + " is " + original.getStatus());
        }

        LocalDate postDate = request != null && request.postDate() != null
                ? request.postDate()
                : LocalDate.now();
        BigDecimal amount = request != null && request.amount() != null
                ? request.amount()
                : original.getAmount();

        PdcCheque resubmission = new PdcCheque(
                null,
                organizationId,
                original.getDirection(),
                original.getChequeNo(),
                original.getBankAccountId(),
                original.getCounterLedgerAccountId(),
                original.getPartyId(),
                amount,
                original.getChequeDate(),
                postDate,
                PdcCheque.STATUS_PENDING,
                original.getBillNo(),
                id,
                null,
                null,
                null,
                0L,
                currentUserId(),
                currentUserId(),
                OffsetDateTime.now(),
                OffsetDateTime.now());

        if (PdcCheque.DIRECTION_PAYMENT.equals(original.getDirection())) {
            enforceDailyPaymentLimit(organizationId, null, postDate, amount);
        }

        PdcCheque saved = chequeRepository.insert(resubmission);
        auditLogWriter.write(organizationId, currentUserId(), ENTITY_TYPE, saved.getId(),
                ActionType.CREATE.name(), null, toAuditJson(saved));

        return enriched(saved.getId(), organizationId);
    }

    // ------------------------------------------------------------------ print

    /** Full header payload for voucher/cheque printing (cheque printing itself is frontend). */
    @Transactional(readOnly = true)
    public PdcDto.ChequeResponse print(Long id) {
        return get(id, null);
    }

    // ------------------------------------------------------------------ limits

    @Transactional
    public PdcDto.LimitResponse upsertLimit(PdcDto.LimitRequest request) {
        Long organizationId = requiredOrganizationId();
        PdcDayLimit existing = dayLimitRepository.find(organizationId, request.limitDate()).orElse(null);

        PdcDayLimit saved = dayLimitRepository.upsert(
                organizationId, request.limitDate(), request.maxTotal(), currentUserId());

        auditLogWriter.write(organizationId, currentUserId(), "PDC_DAY_LIMIT", saved.getId(),
                existing == null ? ActionType.CREATE.name() : ActionType.UPDATE.name(),
                existing == null ? null : toAuditJson(existing), toAuditJson(saved));

        return mapToLimitResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<PdcDto.LimitResponse> listLimits(LocalDate from, LocalDate to) {
        Long organizationId = effectiveOrganizationId();
        return dayLimitRepository.findBetween(organizationId, from, to).stream()
                .map(this::mapToLimitResponse)
                .toList();
    }

    // ------------------------------------------------------------------ report

    @Transactional(readOnly = true)
    public PageResponse<PdcDto.ChequeResponse> report(Long bankAccountId, String status,
                                                      LocalDate fromDate, LocalDate toDate,
                                                      int page, int size) {
        return list(null, status, bankAccountId, fromDate, toDate, page, size);
    }

    // ------------------------------------------------------------------ internals

    private PdcDto.ChequeResponse create(String direction, PdcDto.ChequeRequest request) {
        Long organizationId = requiredOrganizationId();

        PdcCheque cheque = new PdcCheque(
                null,
                organizationId,
                direction,
                request.chequeNo().trim(),
                request.bankAccountId(),
                request.counterLedgerAccountId(),
                request.partyId(),
                request.amount(),
                request.chequeDate(),
                request.postDate(),
                PdcCheque.STATUS_PENDING,
                request.billNo(),
                null,
                null,
                null,
                null,
                0L,
                currentUserId(),
                currentUserId(),
                OffsetDateTime.now(),
                OffsetDateTime.now());

        if (PdcCheque.DIRECTION_PAYMENT.equals(direction)) {
            enforceDailyPaymentLimit(organizationId, null, cheque.getPostDate(), cheque.getAmount());
        }

        PdcCheque saved = chequeRepository.insert(cheque);
        auditLogWriter.write(organizationId, currentUserId(), ENTITY_TYPE, saved.getId(),
                ActionType.CREATE.name(), null, toAuditJson(saved));

        return enriched(saved.getId(), organizationId);
    }

    private PdcDto.ChequeResponse update(Long id, String direction, PdcDto.ChequeUpdateRequest request) {
        Long organizationId = requiredOrganizationId();
        PdcCheque existing = chequeRepository.findById(id, organizationId)
                .orElseThrow(() -> new PdcExceptions.NotFound(id));

        if (!direction.equals(existing.getDirection())) {
            throw new PdcExceptions.NotFound(id);
        }
        if (!PdcCheque.STATUS_PENDING.equals(existing.getStatus())) {
            throw new PdcExceptions.InvalidState(
                    "Only PENDING cheques can be edited; cheque " + id + " is " + existing.getStatus());
        }

        String beforeJson = toAuditJson(existing);
        existing.setChequeNo(request.chequeNo().trim());
        existing.setBankAccountId(request.bankAccountId());
        existing.setCounterLedgerAccountId(request.counterLedgerAccountId());
        existing.setPartyId(request.partyId());
        existing.setAmount(request.amount());
        existing.setChequeDate(request.chequeDate());
        existing.setPostDate(request.postDate());
        existing.setBillNo(request.billNo());
        existing.setUpdatedAt(OffsetDateTime.now());
        existing.setUpdatedBy(currentUserId());

        if (PdcCheque.DIRECTION_PAYMENT.equals(direction)) {
            // Exclude this cheque's own current amount so an in-place edit is judged on the delta.
            enforceDailyPaymentLimit(organizationId, id, existing.getPostDate(), existing.getAmount());
        }

        PdcCheque saved = chequeRepository.updateDetails(existing, request.expectedVersion())
                .orElseThrow(() -> new PdcExceptions.VersionConflict(id));

        auditLogWriter.write(organizationId, currentUserId(), ENTITY_TYPE, id,
                ActionType.UPDATE.name(), beforeJson, toAuditJson(saved));

        return enriched(id, organizationId);
    }

    private PdcDto.ChequeResponse get(Long id, String expectedDirection) {
        Long organizationId = effectiveOrganizationId();
        PdcChequeRepository.ChequeRow row = chequeRepository.findEnrichedById(id, organizationId)
                .orElseThrow(() -> new PdcExceptions.NotFound(id));
        if (expectedDirection != null && !expectedDirection.equals(row.direction())) {
            throw new PdcExceptions.NotFound(id);
        }
        return mapToResponse(row);
    }

    private PageResponse<PdcDto.ChequeResponse> list(String direction, String status, Long bankAccountId,
                                                     LocalDate fromDate, LocalDate toDate,
                                                     int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();
        String normalizedStatus = normalizeStatus(status);

        long totalElements = chequeRepository.countByFilter(
                organizationId, direction, bankAccountId, normalizedStatus, fromDate, toDate);
        List<PdcDto.ChequeResponse> content = chequeRepository
                .findByFilter(organizationId, direction, bankAccountId, normalizedStatus,
                        fromDate, toDate, size, page * size)
                .stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalized = status.trim().toUpperCase();
        if (!FILTER_STATUSES.contains(normalized)) {
            throw new IllegalArgumentException("Unknown cheque status filter: " + status);
        }
        return normalized;
    }

    /**
     * Per-day cheque payment limit: sum of PENDING + CLEARED PAYMENT cheques for the
     * post date plus the incoming amount must not exceed the configured max_total.
     * RECEIPT cheques are never limited.
     */
    private void enforceDailyPaymentLimit(Long organizationId, Long excludeChequeId,
                                          LocalDate postDate, BigDecimal amount) {
        dayLimitRepository.find(organizationId, postDate).ifPresent(limit -> {
            BigDecimal existing = chequeRepository.sumOpenPayments(organizationId, postDate, excludeChequeId);
            if (existing.add(amount).compareTo(limit.getMaxTotal()) > 0) {
                throw new PdcExceptions.LimitExceeded(
                        "Per-day payment limit exceeded for " + postDate + ": existing " + existing
                                + " + new " + amount + " exceeds max total " + limit.getMaxTotal());
            }
        });
    }

    /** Clearing entry: RECEIPT debits the bank, PAYMENT credits it. */
    private Long postClearing(PdcCheque cheque, String narration) {
        boolean receipt = cheque.isReceipt();
        String sourceType = receipt ? "PDC_RECEIPT_CLEARED" : "PDC_PAYMENT_CLEARED";
        return postTwoLines(cheque, sourceType, narration,
                receipt, // receipt: bank is the debit side
                LocalDate.now());
    }

    /** Bounce reversal: RECEIPT credits the bank back, PAYMENT debits it back. */
    private Long postBounce(PdcCheque cheque, String narration) {
        boolean receipt = cheque.isReceipt();
        String sourceType = receipt ? "PDC_RECEIPT_BOUNCE" : "PDC_PAYMENT_BOUNCE";
        return postTwoLines(cheque, sourceType, narration,
                !receipt, // receipt bounce: bank is the credit side
                LocalDate.now());
    }

    /**
     * Posts one balanced bank/counter pair. {@code bankIsDebit} selects the side of the
     * bank line; the counter ledger line takes the opposite side.
     */
    private Long postTwoLines(PdcCheque cheque, String sourceType, String narration,
                              boolean bankIsDebit, LocalDate entryDate) {
        BigDecimal amount = cheque.getAmount();
        BigDecimal zero = BigDecimal.ZERO;
        LedgerPostingContract.LedgerPostingCommand command = new LedgerPostingContract.LedgerPostingCommand(
                cheque.getOrganizationId(),
                null,
                entryDate,
                sourceType,
                cheque.getId(),
                narration,
                List.of(
                        new LedgerPostingContract.LedgerLine(
                                cheque.getBankAccountId(),
                                bankIsDebit ? amount : zero,
                                bankIsDebit ? zero : amount,
                                cheque.getPartyId(), null, cheque.getChequeNo(), narration),
                        new LedgerPostingContract.LedgerLine(
                                cheque.getCounterLedgerAccountId(),
                                bankIsDebit ? zero : amount,
                                bankIsDebit ? amount : zero,
                                cheque.getPartyId(), null, cheque.getChequeNo(), narration)));
        return ledgerPostingContract.postBalancedEntry(command);
    }

    private String defaultNarration(PdcCheque cheque, String narration) {
        String base = "PDC " + cheque.getDirection().toLowerCase() + " cheque " + cheque.getChequeNo();
        return narration == null || narration.isBlank() ? base : base + ": " + narration.trim();
    }

    private PdcDto.ChequeResponse enriched(Long id, Long organizationId) {
        return chequeRepository.findEnrichedById(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new PdcExceptions.NotFound(id));
    }

    private PdcDto.ChequeResponse mapToResponse(PdcChequeRepository.ChequeRow row) {
        return new PdcDto.ChequeResponse(
                row.id(),
                row.organizationId(),
                row.direction(),
                row.chequeNo(),
                row.bankAccountId(),
                row.bankAccountName(),
                row.counterLedgerAccountId(),
                row.counterLedgerName(),
                row.partyId(),
                row.partyName(),
                row.amount(),
                row.chequeDate(),
                row.postDate(),
                row.status(),
                row.billNo(),
                row.resubmissionOfId(),
                row.clearedAt(),
                row.clearNarration(),
                row.journalEntryId(),
                row.version(),
                row.createdAt(),
                row.updatedAt());
    }

    private PdcDto.LimitResponse mapToLimitResponse(PdcDayLimit limit) {
        return new PdcDto.LimitResponse(
                limit.getId(),
                limit.getOrganizationId(),
                limit.getLimitDate(),
                limit.getMaxTotal(),
                limit.getCreatedAt(),
                limit.getUpdatedAt());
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

    private String toAuditJson(PdcCheque cheque) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", cheque.getId());
        snapshot.put("direction", cheque.getDirection());
        snapshot.put("chequeNo", cheque.getChequeNo());
        snapshot.put("bankAccountId", cheque.getBankAccountId());
        snapshot.put("counterLedgerAccountId", cheque.getCounterLedgerAccountId());
        snapshot.put("partyId", cheque.getPartyId());
        snapshot.put("amount", cheque.getAmount());
        snapshot.put("chequeDate", cheque.getChequeDate() == null ? null : cheque.getChequeDate().toString());
        snapshot.put("postDate", cheque.getPostDate() == null ? null : cheque.getPostDate().toString());
        snapshot.put("status", cheque.getStatus());
        snapshot.put("billNo", cheque.getBillNo());
        snapshot.put("resubmissionOfId", cheque.getResubmissionOfId());
        snapshot.put("journalEntryId", cheque.getJournalEntryId());
        snapshot.put("version", cheque.getVersion());
        return serializeAuditSnapshot(snapshot);
    }

    private String toAuditJson(PdcDayLimit limit) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", limit.getId());
        snapshot.put("limitDate", limit.getLimitDate() == null ? null : limit.getLimitDate().toString());
        snapshot.put("maxTotal", limit.getMaxTotal());
        return serializeAuditSnapshot(snapshot);
    }

    private String serializeAuditSnapshot(Map<String, Object> snapshot) {
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize PDC audit snapshot", exception);
        }
    }
}
