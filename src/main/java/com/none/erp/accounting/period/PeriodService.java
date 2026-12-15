package com.none.erp.accounting.period;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.accounting.application.service.JournalPostingEngine;
import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.Account;
import com.none.erp.accounting.domain.model.AccountingPeriod;
import com.none.erp.accounting.domain.model.JournalEntry;
import com.none.erp.accounting.domain.repository.AccountingPeriodRepository;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import com.none.erp.accounting.domain.repository.FinancialStatementRepository;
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
 * Accounting-period lifecycle: create (rejecting overlapping ranges), list/get, and the
 * OPEN -> CLOSED -> LOCKED workflow plus the year-end carry forward.
 *
 * <p>Status rules: {@code close} is OPEN -> CLOSED (refused for CLOSED/LOCKED periods —
 * posted entries stay posted); {@code reopen} is CLOSED -> OPEN, refused with
 * 409 while any LATER period is LOCKED; {@code lock} is CLOSED -> LOCKED and is terminal
 * (subsequent reopen attempts get a 409). {@code closeYear} validates the period is the
 * org's latest CLOSED fiscal period, nets INCOME against EXPENSE for the period range and
 * posts ONE idempotent {@code YEAR_END_CLOSE} journal entry through the single
 * {@link JournalPostingEngine} posting path (debit each income balance, credit each
 * expense balance, balancing line to retained earnings), then locks the period. A zero
 * net skips the journal and just locks.</p>
 */
@Service
public class PeriodService {

    private static final String PERIOD_ENTITY = "ACCOUNTING_PERIOD";
    private static final String YEAR_END_SOURCE = JournalPostingEngine.SOURCE_YEAR_END_CLOSE;

    private final AccountingPeriodRepository periods;
    private final AccountingRepository repository;
    private final FinancialStatementRepository statements;
    private final JournalPostingEngine postingEngine;
    private final AuditLogWriter audit;
    private final ObjectMapper objectMapper;

    public PeriodService(AccountingPeriodRepository periods, AccountingRepository repository,
                         FinancialStatementRepository statements, JournalPostingEngine postingEngine,
                         AuditLogWriter audit, ObjectMapper objectMapper) {
        this.periods = periods;
        this.repository = repository;
        this.statements = statements;
        this.postingEngine = postingEngine;
        this.audit = audit;
        this.objectMapper = objectMapper;
    }

    // --- CRUD -----------------------------------------------------------------

    @Transactional
    public PeriodDto.PeriodResponse create(PeriodDto.CreatePeriodRequest request) {
        Long org = organizationId();
        if (request.endDate().isBefore(request.startDate())) {
            throw new IllegalArgumentException("Period end date must not precede start date");
        }
        if (periods.overlapsPeriod(org, request.startDate(), request.endDate(), null)) {
            throw new AccountingExceptions.PeriodOverlap(
                    "The requested period " + request.startDate() + ".." + request.endDate()
                            + " overlaps an existing accounting period in this organization");
        }
        OffsetDateTime now = OffsetDateTime.now();
        AccountingPeriod saved = periods.createPeriod(new AccountingPeriod(null, org,
                request.periodName().trim(), request.startDate(), request.endDate(),
                AccountingPeriod.STATUS_OPEN, null, null, 0L, now, now, userId(), userId()));
        audit.write(org, userId(), PERIOD_ENTITY, saved.getId(), ActionType.CREATE.name(), null, json(saved));
        return response(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<PeriodDto.PeriodResponse> list(int page, int size) {
        PageRequestValidator.validate(page, size);
        Long org = effectiveOrganizationId();
        long total = periods.countPeriods(org);
        List<PeriodDto.PeriodResponse> content = periods.listPeriods(org, size, page * size).stream()
                .map(this::response).toList();
        return PageResponse.of(content, page, size, total);
    }

    @Transactional(readOnly = true)
    public PeriodDto.PeriodResponse get(Long id) {
        return response(load(id));
    }

    // --- Workflow -------------------------------------------------------------

    @Transactional
    public PeriodDto.PeriodResponse close(Long id) {
        AccountingPeriod period = load(id);
        if (!AccountingPeriod.STATUS_OPEN.equals(period.getStatus())) {
            throw new AccountingExceptions.IllegalStatusTransition(
                    "Period " + period.getPeriodName() + " is " + period.getStatus()
                            + "; only OPEN periods can be closed");
        }
        transition(period, AccountingPeriod.STATUS_CLOSED, "close");
        return response(reload(id));
    }

    @Transactional
    public PeriodDto.PeriodResponse reopen(Long id) {
        AccountingPeriod period = load(id);
        if (AccountingPeriod.STATUS_LOCKED.equals(period.getStatus())) {
            throw new AccountingExceptions.PeriodClosed(
                    "Accounting period " + period.getPeriodName() + " is LOCKED and cannot be reopened");
        }
        if (!AccountingPeriod.STATUS_CLOSED.equals(period.getStatus())) {
            throw new AccountingExceptions.IllegalStatusTransition(
                    "Period " + period.getPeriodName() + " is " + period.getStatus() + "; only CLOSED periods can be reopened");
        }
        if (periods.existsLockedPeriodStartingAfter(period.getOrganizationId(), period.getStartDate())) {
            throw new AccountingExceptions.PeriodClosed(
                    "Accounting period " + period.getPeriodName() + " cannot be reopened: a later period is LOCKED");
        }
        transition(period, AccountingPeriod.STATUS_OPEN, "reopen");
        return response(reload(id));
    }

    @Transactional
    public PeriodDto.PeriodResponse lock(Long id) {
        AccountingPeriod period = load(id);
        if (!AccountingPeriod.STATUS_CLOSED.equals(period.getStatus())) {
            throw new AccountingExceptions.IllegalStatusTransition(
                    "Period " + period.getPeriodName() + " is " + period.getStatus() + "; only CLOSED periods can be locked");
        }
        transition(period, AccountingPeriod.STATUS_LOCKED, "lock");
        return response(reload(id));
    }

    // --- Year-end carry forward ----------------------------------------------

    @Transactional
    public PeriodDto.CloseYearResponse closeYear(Long id, PeriodDto.CloseYearRequest request) {
        Long org = organizationId();
        AccountingPeriod period = load(id, org);
        if (!AccountingPeriod.STATUS_CLOSED.equals(period.getStatus())) {
            throw new AccountingExceptions.IllegalStatusTransition(
                    "Period " + period.getPeriodName() + " is " + period.getStatus()
                            + "; year-end close requires a CLOSED period");
        }
        if (periods.existsClosedOrLockedPeriodEndingAfter(org, period.getEndDate())) {
            throw new AccountingExceptions.IllegalStatusTransition(
                    "Period " + period.getPeriodName() + " is not the latest CLOSED fiscal period of this organization");
        }
        Account retainedEarnings = repository.findAccount(request.retainedEarningsAccountId(), org)
                .orElseThrow(() -> new AccountingExceptions.NotFound("Account", request.retainedEarningsAccountId()));

        List<FinancialStatementRepository.AccountBalanceRow> balances =
                statements.accountBalances(org, period.getStartDate(), period.getEndDate());

        List<JournalPostingEngine.PostingLine> lines = new ArrayList<>();
        BigDecimal netProfit = BigDecimal.ZERO;
        for (FinancialStatementRepository.AccountBalanceRow row : balances) {
            BigDecimal debit = money(row.totalDebit());
            BigDecimal credit = money(row.totalCredit());
            BigDecimal natural; // signed balance in the account's natural direction
            if ("INCOME".equals(row.accountType())) {
                natural = credit.subtract(debit); // income is credit-natured
                netProfit = netProfit.add(natural);
            } else if ("EXPENSE".equals(row.accountType())) {
                natural = debit.subtract(credit); // expense is debit-natured
                netProfit = netProfit.subtract(natural); // profit = income - expense
            } else {
                continue;
            }
            if (natural.signum() > 0) {
                // Income: debit the credit balance to zero it. Expense: credit the debit balance.
                lines.add("INCOME".equals(row.accountType())
                        ? new JournalPostingEngine.PostingLine(row.accountId(), natural, null, null, null, null, null)
                        : new JournalPostingEngine.PostingLine(row.accountId(), null, natural, null, null, null, null));
            } else if (natural.signum() < 0) {
                // Over-drawn side: reverse direction instead of emitting a negative amount.
                lines.add("INCOME".equals(row.accountType())
                        ? new JournalPostingEngine.PostingLine(row.accountId(), null, natural.negate(), null, null, null, null)
                        : new JournalPostingEngine.PostingLine(row.accountId(), natural.negate(), null, null, null, null, null));
            }
        }
        netProfit = money(netProfit);

        Long journalEntryId = null;
        boolean posted = false;
        if (netProfit.signum() != 0) {
            // Retained earnings takes the balance: credited on profit, debited on loss.
            // sourceType/sourceId make the entry idempotent, so a retried close-year
            // (or a retry after a post-lock failure) cannot double-post.
            if (netProfit.signum() > 0) {
                lines.add(new JournalPostingEngine.PostingLine(retainedEarnings.getId(), null, netProfit,
                        null, null, null, null));
            } else {
                lines.add(new JournalPostingEngine.PostingLine(retainedEarnings.getId(), netProfit.negate(), null,
                        null, null, null, null));
            }
            JournalEntry postedEntry = postingEngine.post(new JournalPostingEngine.PostingRequest(org, null,
                    period.getEndDate(), YEAR_END_SOURCE, period.getId(),
                    "Year-end close " + period.getPeriodName() + " to " + retainedEarnings.getName(), lines));
            journalEntryId = postedEntry.getId();
            posted = true;
        }

        transition(period, AccountingPeriod.STATUS_LOCKED, "close-year");
        audit.write(org, userId(), PERIOD_ENTITY, period.getId(), ActionType.UPDATE.name(), json(period), null);
        return new PeriodDto.CloseYearResponse(period.getId(), period.getPeriodName(),
                AccountingPeriod.STATUS_LOCKED, journalEntryId, netProfit, posted);
    }

    // --- Helpers --------------------------------------------------------------

    private AccountingPeriod load(Long id) {
        return load(id, effectiveOrganizationId());
    }

    private AccountingPeriod load(Long id, Long org) {
        return periods.findPeriod(id, org)
                .orElseThrow(() -> new AccountingExceptions.NotFound("Accounting period", id));
    }

    /**
     * Optimistic status transition: stamps close metadata on CLOSED/LOCKED targets, bumps
     * the version through the port, and audits the change. Re-reads the period first so
     * the audit "before" snapshot carries the outgoing status.
     */
    private void transition(AccountingPeriod period, String targetStatus, String action) {
        boolean closing = AccountingPeriod.STATUS_CLOSED.equals(targetStatus)
                || AccountingPeriod.STATUS_LOCKED.equals(targetStatus);
        String before = json(period);
        Long closedBy = closing ? userId() : null;
        OffsetDateTime closedAt = closing ? OffsetDateTime.now() : null;
        AccountingPeriod updated = periods
                .updatePeriodStatus(period.getId(), period.getOrganizationId(), targetStatus,
                        period.getVersion(), closedBy, closedAt)
                .orElseThrow(() -> new AccountingExceptions.VersionConflict("Accounting period", period.getId()));
        audit.write(period.getOrganizationId(), userId(), PERIOD_ENTITY, period.getId(),
                ActionType.UPDATE.name(), before, json(updated));
    }

    private AccountingPeriod reload(Long id) {
        // Refresh in-memory copy after transition for the response mapping.
        return load(id);
    }

    private PeriodDto.PeriodResponse response(AccountingPeriod p) {
        return new PeriodDto.PeriodResponse(p.getId(), p.getOrganizationId(), p.getPeriodName(),
                p.getStartDate(), p.getEndDate(), p.getStatus(), p.getClosedBy(), p.getClosedAt(),
                p.getVersion(), p.getCreatedAt(), p.getUpdatedAt());
    }

    private BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private Long organizationId() {
        return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private Long userId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String json(AccountingPeriod p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("organizationId", p.getOrganizationId());
        m.put("periodName", p.getPeriodName());
        m.put("startDate", String.valueOf(p.getStartDate()));
        m.put("endDate", String.valueOf(p.getEndDate()));
        m.put("status", p.getStatus());
        m.put("version", p.getVersion());
        try {
            return objectMapper.writeValueAsString(m);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize accounting period audit snapshot", ex);
        }
    }
}
