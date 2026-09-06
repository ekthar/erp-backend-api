package com.none.erp.accounting.voucher.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.accounting.application.service.JournalPostingEngine;
import com.none.erp.accounting.voucher.application.dto.VoucherDto;
import com.none.erp.accounting.voucher.domain.exception.VoucherExceptions;
import com.none.erp.accounting.voucher.domain.model.Voucher;
import com.none.erp.accounting.voucher.domain.model.VoucherLine;
import com.none.erp.accounting.voucher.domain.model.VoucherPrintData;
import com.none.erp.accounting.voucher.domain.model.VoucherType;
import com.none.erp.accounting.voucher.domain.repository.VoucherRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.domain.type.ActionType;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Voucher use cases. Creation and posting happen in ONE transaction: the voucher
 * header and lines are inserted, the number is allocated from
 * {@code voucher_sequences} (row-locked by the counter upsert), then
 * {@link JournalPostingEngine#post} persists the balanced journal entry with
 * {@code sourceType = "VOUCHER_<TYPE>"} and {@code sourceId = voucher id}; the
 * returned entry id is written back onto the voucher. Any failure (unbalanced lines,
 * inactive account) rolls the whole voucher back.
 *
 * <p>Voiding is a POSTED -&gt; VOID status transition with an in-SQL optimistic
 * version bump; the original journal entry deliberately stays untouched — void does
 * NOT auto-post a reversal entry (reversals are posted as separate vouchers).</p>
 */
@Service
public class VoucherService {

    private static final String ENTITY = "VOUCHER";
    private static final String SOURCE_TYPE_PREFIX = "VOUCHER_";
    private static final String STATUS_POSTED = "POSTED";
    private static final String STATUS_VOID = "VOID";

    private final VoucherRepository repository;
    private final VoucherValidationService validation;
    private final VoucherNumberGenerator numberGenerator;
    private final JournalPostingEngine postingEngine;
    private final AuditLogWriter audit;
    private final ObjectMapper objectMapper;

    public VoucherService(VoucherRepository repository, VoucherValidationService validation,
                          VoucherNumberGenerator numberGenerator, JournalPostingEngine postingEngine,
                          AuditLogWriter audit, ObjectMapper objectMapper) {
        this.repository = repository;
        this.validation = validation;
        this.numberGenerator = numberGenerator;
        this.postingEngine = postingEngine;
        this.audit = audit;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public VoucherDto.VoucherResponse create(VoucherDto.CreateVoucherRequest request) {
        Long org = organizationId();
        Long userId = userId();
        VoucherValidationService.ValidatedVoucher validated =
                validation.validate(request.voucherType(), request);

        long counter = repository.nextVoucherNumber(org, validated.type().name());
        String voucherNo = numberGenerator.generate(validated.type(),
                request.voucherDate().getYear(), counter);

        Voucher voucher = new Voucher();
        voucher.setOrganizationId(org);
        voucher.setVoucherType(validated.type().name());
        voucher.setVoucherNo(voucherNo);
        voucher.setVoucherDate(request.voucherDate());
        voucher.setReferenceDate(request.referenceDate());
        voucher.setCashBankAccountId(request.cashBankAccountId());
        voucher.setCostCenterId(request.costCenterId());
        voucher.setChequeNumber(request.chequeNumber());
        voucher.setNarration(request.narration());
        voucher.setBillWise(request.billWise());
        voucher.setTotalAmount(total(validated.lines()));
        voucher.setStatus(STATUS_POSTED);
        voucher.setVersion(0L);
        OffsetDateTime now = OffsetDateTime.now();
        voucher.setCreatedAt(now);
        voucher.setUpdatedAt(now);
        voucher.setCreatedBy(userId);
        voucher.setUpdatedBy(userId);
        Voucher saved = repository.insertVoucher(voucher);

        List<VoucherLine> lines = toLines(saved.getId(), validated.lines());
        repository.insertVoucherLines(saved.getId(), lines);

        var postingRequest = new JournalPostingEngine.PostingRequest(
                org, null, request.voucherDate(), SOURCE_TYPE_PREFIX + validated.type().name(),
                saved.getId(), request.narration(),
                lines.stream()
                        .map(l -> new JournalPostingEngine.PostingLine(l.getAccountId(), l.getDebit(),
                                l.getCredit(), l.getPartyId(), l.getCostCenterId(), l.getBillNo(),
                                l.getNarration()))
                        .toList());
        Long journalEntryId = postingEngine.post(postingRequest).getId();
        repository.updateJournalEntryId(saved.getId(), org, journalEntryId);
        saved.setJournalEntryId(journalEntryId);

        audit.write(org, userId, ENTITY, saved.getId(), ActionType.CREATE.name(), null, json(saved));
        return response(saved, toLineResponses(lines));
    }

    @Transactional(readOnly = true)
    public VoucherDto.VoucherResponse get(Long id) {
        Long org = CurrentUserContext.getEffectiveOrganizationId();
        Voucher voucher = repository.findVoucher(id, org)
                .orElseThrow(() -> new VoucherExceptions.NotFound(id));
        return response(voucher, toLineResponses(repository.findVoucherLines(voucher.getId())));
    }

    @Transactional(readOnly = true)
    public PageResponse<VoucherDto.VoucherResponse> list(int page, int size, String voucherType,
                                                         LocalDate fromDate, LocalDate toDate) {
        PageRequestValidator.validate(page, size);
        Long org = CurrentUserContext.getEffectiveOrganizationId();
        String type = normalizedType(voucherType);
        long total = repository.countVouchers(org, type, fromDate, toDate);
        List<VoucherDto.VoucherResponse> content = repository
                .listVouchers(org, type, fromDate, toDate, size, page * size)
                .stream().map(v -> response(v, null)).toList();
        return PageResponse.of(content, page, size, total);
    }

    @Transactional(readOnly = true)
    public VoucherDto.VoucherPrintResponse print(Long id) {
        Long org = CurrentUserContext.getEffectiveOrganizationId();
        VoucherPrintData data = repository.loadPrintData(id, org)
                .orElseThrow(() -> new VoucherExceptions.NotFound(id));
        List<VoucherDto.VoucherPrintLine> lines = data.lines().stream()
                .map(l -> new VoucherDto.VoucherPrintLine(l.lineNo(), l.accountId(), l.accountCode(),
                        l.accountName(), l.debit(), l.credit(), l.partyId(), l.billNo(),
                        l.billDate(), l.costCenterId(), l.narration()))
                .toList();
        return new VoucherDto.VoucherPrintResponse(data.id(), data.orgName(), data.orgCode(),
                data.voucherNo(), data.voucherType(), data.voucherDate(), data.referenceDate(),
                data.cashBankAccountId(), data.cashBankAccountName(), data.chequeNumber(),
                data.narration(), data.billWise(), data.totalAmount(), data.status(),
                AmountInWords.format(data.totalAmount()), lines);
    }

    /**
     * POSTED -&gt; VOID only; conflicts surface as 409. When {@code expectedVersion}
     * is provided it is matched in the UPDATE WHERE clause (optimistic locking).
     */
    @Transactional
    public VoucherDto.VoucherResponse voidVoucher(Long id, Long expectedVersion) {
        Long org = organizationId();
        Long userId = userId();
        Voucher existing = repository.findVoucher(id, org)
                .orElseThrow(() -> new VoucherExceptions.NotFound(id));
        if (!STATUS_POSTED.equals(existing.getStatus())) {
            throw new VoucherExceptions.StatusConflict(
                    "Voucher " + id + " is " + existing.getStatus() + "; only POSTED vouchers can be voided");
        }
        String before = json(existing);
        boolean updated = repository.markVoid(id, org, expectedVersion, userId, OffsetDateTime.now());
        if (!updated) {
            throw expectedVersion != null
                    ? new VoucherExceptions.VersionConflict(id)
                    : new VoucherExceptions.StatusConflict(
                            "Voucher " + id + " is no longer POSTED; only POSTED vouchers can be voided");
        }
        Voucher reloaded = repository.findVoucher(id, org).orElse(existing);
        audit.write(org, userId, ENTITY, id, ActionType.UPDATE.name(), before, json(reloaded));
        return response(reloaded, toLineResponses(repository.findVoucherLines(id)));
    }

    // --- Helpers --------------------------------------------------------------

    private List<VoucherLine> toLines(Long voucherId, List<VoucherDto.VoucherLineRequest> requests) {
        List<VoucherLine> lines = new ArrayList<>();
        for (int i = 0; i < requests.size(); i++) {
            VoucherDto.VoucherLineRequest r = requests.get(i);
            VoucherLine line = new VoucherLine();
            line.setVoucherId(voucherId);
            line.setLineNo(i + 1);
            line.setAccountId(r.accountId());
            line.setDebit(money(r.debit()));
            line.setCredit(money(r.credit()));
            line.setPartyId(r.partyId());
            line.setBillNo(r.billNo());
            line.setBillDate(r.billDate());
            line.setCostCenterId(r.costCenterId());
            line.setNarration(r.narration());
            lines.add(line);
        }
        return lines;
    }

    private List<VoucherDto.VoucherLineResponse> toLineResponses(List<VoucherLine> lines) {
        return lines.stream()
                .map(l -> new VoucherDto.VoucherLineResponse(l.getId(), l.getLineNo(), l.getAccountId(),
                        l.getDebit(), l.getCredit(), l.getPartyId(), l.getBillNo(), l.getBillDate(),
                        l.getCostCenterId(), l.getNarration()))
                .toList();
    }

    private BigDecimal total(List<VoucherDto.VoucherLineRequest> lines) {
        BigDecimal total = BigDecimal.ZERO;
        for (VoucherDto.VoucherLineRequest line : lines) {
            total = total.add(money(line.debit()));
        }
        return total;
    }

    private String normalizedType(String voucherType) {
        if (voucherType == null || voucherType.isBlank()) {
            return null;
        }
        // Unknown filter values simply match nothing, like the other list filters.
        return voucherType.trim().toUpperCase(java.util.Locale.ROOT);
    }

    private Long organizationId() {
        return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new);
    }

    private Long userId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private VoucherDto.VoucherResponse response(Voucher v, List<VoucherDto.VoucherLineResponse> lines) {
        return new VoucherDto.VoucherResponse(v.getId(), v.getOrganizationId(), v.getVoucherType(),
                v.getVoucherNo(), v.getVoucherDate(), v.getReferenceDate(), v.getCashBankAccountId(),
                v.getCostCenterId(), v.getChequeNumber(), v.getNarration(), v.isBillWise(),
                v.getTotalAmount(), v.getStatus(), v.getJournalEntryId(), v.getVersion(),
                v.getCreatedAt(), v.getUpdatedAt(), lines);
    }

    private String json(Voucher v) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", v.getId());
        m.put("organizationId", v.getOrganizationId());
        m.put("voucherType", v.getVoucherType());
        m.put("voucherNo", v.getVoucherNo());
        m.put("voucherDate", v.getVoucherDate());
        m.put("totalAmount", v.getTotalAmount());
        m.put("status", v.getStatus());
        m.put("journalEntryId", v.getJournalEntryId());
        m.put("version", v.getVersion());
        try {
            return objectMapper.writeValueAsString(m);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize voucher audit snapshot", ex);
        }
    }
}
