package com.none.erp.accounting.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.Account;
import com.none.erp.accounting.domain.model.AccountGroup;
import com.none.erp.accounting.domain.model.JournalEntry;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Chart-of-accounts CRUD, manual journal posting, and the trial balance.
 *
 * <p>Manual posting delegates to the reusable {@link JournalPostingEngine}, so validation
 * and insert logic live in exactly one place and are shared with event-driven postings.
 * Persistence goes through the {@link AccountingRepository} port, keeping this service lean
 * and unit-testable with Mockito.</p>
 */
@Service
public class AccountingService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String GROUP_ENTITY = "ACCOUNT_GROUP";
    private static final String ACCOUNT_ENTITY = "ACCOUNT";

    private final AccountingRepository repository;
    private final JournalPostingEngine postingEngine;
    private final AuditLogWriter audit;
    private final ObjectMapper objectMapper;

    public AccountingService(AccountingRepository repository, JournalPostingEngine postingEngine,
                             AuditLogWriter audit, ObjectMapper objectMapper) {
        this.repository = repository;
        this.postingEngine = postingEngine;
        this.audit = audit;
        this.objectMapper = objectMapper;
    }

    // --- Account groups -------------------------------------------------------

    @Transactional
    public AccountingDto.AccountGroupResponse createGroup(AccountingDto.CreateAccountGroupRequest request) {
        Long org = organizationId();
        String code = normalized(request.code());
        if (repository.existsGroupCode(code, org)) {
            throw new AccountingExceptions.AlreadyExists(code);
        }
        validateParent(request.parentId(), org, null);
        OffsetDateTime now = OffsetDateTime.now();
        AccountGroup saved = repository.createGroup(new AccountGroup(null, org, request.parentId(), code,
                request.name().trim(), normalized(request.groupType()), false, true, 0L, now, now, userId(), userId()));
        audit.write(org, userId(), GROUP_ENTITY, saved.getId(), "CREATE", null, jsonGroup(saved));
        return group(saved);
    }

    @Transactional
    public AccountingDto.AccountGroupResponse updateGroup(Long id, AccountingDto.UpdateAccountGroupRequest request) {
        Long org = organizationId();
        AccountGroup existing = repository.findGroup(id, org)
                .orElseThrow(() -> new AccountingExceptions.NotFound("Account group", id));
        validateParent(request.parentId(), org, id);
        String before = jsonGroup(existing);
        existing.setName(request.name().trim());
        existing.setParentId(request.parentId());
        if (request.groupType() != null && !request.groupType().isBlank()) {
            existing.setGroupType(normalized(request.groupType()));
        }
        existing.setActive(request.active());
        existing.setUpdatedAt(OffsetDateTime.now());
        existing.setUpdatedBy(userId());
        AccountGroup saved = repository.updateGroup(existing, request.expectedVersion())
                .orElseThrow(() -> new AccountingExceptions.VersionConflict("Account group", id));
        audit.write(org, userId(), GROUP_ENTITY, id, "UPDATE", before, jsonGroup(saved));
        return group(saved);
    }

    @Transactional(readOnly = true)
    public AccountingDto.AccountGroupResponse getGroup(Long id) {
        return group(repository.findGroup(id, effectiveOrganizationId())
                .orElseThrow(() -> new AccountingExceptions.NotFound("Account group", id)));
    }

    @Transactional(readOnly = true)
    public PageResponse<AccountingDto.AccountGroupResponse> listGroups(int page, int size) {
        validatePage(page, size);
        Long org = effectiveOrganizationId();
        long total = repository.countGroups(org);
        List<AccountingDto.AccountGroupResponse> content = repository
                .listGroups(org, size, page * size).stream().map(this::group).toList();
        return PageResponse.of(content, page, size, total);
    }

    // --- Accounts -------------------------------------------------------------

    @Transactional
    public AccountingDto.AccountResponse createAccount(AccountingDto.CreateAccountRequest request) {
        Long org = organizationId();
        if (!repository.existsGroupId(request.accountGroupId(), org)) {
            throw new AccountingExceptions.InvalidParent(request.accountGroupId());
        }
        String code = normalized(request.code());
        if (repository.existsAccountCode(code, org)) {
            throw new AccountingExceptions.AlreadyExists(code);
        }
        OffsetDateTime now = OffsetDateTime.now();
        String currency = request.currency() == null ? "INR" : request.currency().toUpperCase(Locale.ROOT);
        Account saved = repository.createAccount(new Account(null, org, request.accountGroupId(), code,
                request.name().trim(), normalized(request.accountType()), currency, request.controlAccount(),
                true, 0L, now, now, userId(), userId()));
        audit.write(org, userId(), ACCOUNT_ENTITY, saved.getId(), "CREATE", null, jsonAccount(saved));
        return account(saved);
    }

    @Transactional
    public AccountingDto.AccountResponse updateAccount(Long id, AccountingDto.UpdateAccountRequest request) {
        Long org = organizationId();
        Account existing = repository.findAccount(id, org)
                .orElseThrow(() -> new AccountingExceptions.NotFound("Account", id));
        if (!repository.existsGroupId(request.accountGroupId(), org)) {
            throw new AccountingExceptions.InvalidParent(request.accountGroupId());
        }
        String before = jsonAccount(existing);
        existing.setName(request.name().trim());
        existing.setAccountGroupId(request.accountGroupId());
        existing.setControlAccount(request.controlAccount());
        existing.setActive(request.active());
        existing.setUpdatedAt(OffsetDateTime.now());
        existing.setUpdatedBy(userId());
        Account saved = repository.updateAccount(existing, request.expectedVersion())
                .orElseThrow(() -> new AccountingExceptions.VersionConflict("Account", id));
        audit.write(org, userId(), ACCOUNT_ENTITY, id, "UPDATE", before, jsonAccount(saved));
        return account(saved);
    }

    @Transactional(readOnly = true)
    public AccountingDto.AccountResponse getAccount(Long id) {
        return account(repository.findAccount(id, effectiveOrganizationId())
                .orElseThrow(() -> new AccountingExceptions.NotFound("Account", id)));
    }

    @Transactional(readOnly = true)
    public PageResponse<AccountingDto.AccountResponse> listAccounts(int page, int size) {
        validatePage(page, size);
        Long org = effectiveOrganizationId();
        long total = repository.countAccounts(org);
        List<AccountingDto.AccountResponse> content = repository
                .listAccounts(org, size, page * size).stream().map(this::account).toList();
        return PageResponse.of(content, page, size, total);
    }

    // --- Journal posting ------------------------------------------------------

    @Transactional
    public AccountingDto.JournalEntryResponse postJournal(AccountingDto.PostJournalRequest request) {
        Long org = organizationId();
        List<JournalPostingEngine.PostingLine> lines = request.lines().stream()
                .map(l -> new JournalPostingEngine.PostingLine(l.accountId(), l.debit(), l.credit(),
                        l.partyId(), l.costCenterId(), l.referenceNo(), l.narration()))
                .toList();
        JournalEntry posted = postingEngine.post(new JournalPostingEngine.PostingRequest(org, null,
                request.entryDate(), request.sourceType(), request.sourceId(), request.narration(), lines));
        return journal(posted);
    }

    @Transactional(readOnly = true)
    public AccountingDto.JournalEntryResponse getJournalEntry(Long id) {
        return journal(repository.findJournalEntry(id, effectiveOrganizationId())
                .orElseThrow(() -> new AccountingExceptions.NotFound("Journal entry", id)));
    }

    @Transactional(readOnly = true)
    public PageResponse<AccountingDto.JournalEntryResponse> listJournalEntries(int page, int size) {
        validatePage(page, size);
        Long org = effectiveOrganizationId();
        long total = repository.countJournalEntries(org);
        List<AccountingDto.JournalEntryResponse> content = repository
                .listJournalEntries(org, size, page * size).stream().map(this::journal).toList();
        return PageResponse.of(content, page, size, total);
    }

    // --- Trial balance --------------------------------------------------------

    @Transactional(readOnly = true)
    public AccountingDto.TrialBalanceResponse trialBalance(LocalDate from, LocalDate to) {
        Long org = effectiveOrganizationId();
        List<AccountingDto.TrialBalanceLine> lines = repository.trialBalance(org, from, to).stream()
                .map(r -> {
                    BigDecimal debit = money(r.totalDebit());
                    BigDecimal credit = money(r.totalCredit());
                    return new AccountingDto.TrialBalanceLine(r.accountId(), r.code(), r.name(),
                            debit, credit, debit.subtract(credit));
                }).toList();
        BigDecimal debit = lines.stream().map(AccountingDto.TrialBalanceLine::debit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credit = lines.stream().map(AccountingDto.TrialBalanceLine::credit).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new AccountingDto.TrialBalanceResponse(from, to, lines, debit, credit);
    }

    // --- Helpers --------------------------------------------------------------

    private void validateParent(Long parentId, Long org, Long groupId) {
        if (parentId == null) {
            return;
        }
        if (groupId != null && groupId.equals(parentId)) {
            throw new AccountingExceptions.SelfParent();
        }
        if (!repository.existsGroupId(parentId, org)) {
            throw new AccountingExceptions.InvalidParent(parentId);
        }
        if (groupId == null) {
            return;
        }
        Long cursor = parentId;
        Set<Long> visited = new HashSet<>();
        while (cursor != null) {
            if (cursor.equals(groupId)) {
                throw new AccountingExceptions.Cycle();
            }
            if (!visited.add(cursor)) {
                return;
            }
            AccountGroup parent = repository.findGroup(cursor, org).orElse(null);
            cursor = parent == null ? null : parent.getParentId();
        }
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

    private String normalized(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page must be greater than or equal to zero");
        }
        if (size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }

    private AccountingDto.AccountGroupResponse group(AccountGroup g) {
        return new AccountingDto.AccountGroupResponse(g.getId(), g.getOrganizationId(), g.getParentId(),
                g.getCode(), g.getName(), g.getGroupType(), g.isSystem(), g.isActive(), g.getVersion(),
                g.getCreatedAt(), g.getUpdatedAt());
    }

    private AccountingDto.AccountResponse account(Account a) {
        return new AccountingDto.AccountResponse(a.getId(), a.getOrganizationId(), a.getAccountGroupId(),
                a.getCode(), a.getName(), a.getAccountType(), a.getCurrency(), a.isControlAccount(),
                a.isActive(), a.getVersion(), a.getCreatedAt(), a.getUpdatedAt());
    }

    private AccountingDto.JournalEntryResponse journal(JournalEntry entry) {
        List<AccountingDto.JournalLineResponse> lines = entry.getLines().stream()
                .map(l -> new AccountingDto.JournalLineResponse(l.getId(), l.getAccountId(),
                        money(l.getDebit()), money(l.getCredit()), l.getPartyId(), l.getCostCenterId(),
                        l.getReferenceNo(), l.getNarration()))
                .toList();
        return new AccountingDto.JournalEntryResponse(entry.getId(), entry.getOrganizationId(), entry.getStoreId(),
                entry.getEntryNo(), entry.getEntryDate(), entry.getSourceType(), entry.getSourceId(),
                entry.getNarration(), entry.getStatus(), entry.getPostedAt(), lines);
    }

    private String jsonGroup(AccountGroup g) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", g.getId());
        m.put("organizationId", g.getOrganizationId());
        m.put("parentId", g.getParentId());
        m.put("code", g.getCode());
        m.put("name", g.getName());
        m.put("groupType", g.getGroupType());
        m.put("active", g.isActive());
        m.put("version", g.getVersion());
        return json(m);
    }

    private String jsonAccount(Account a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.getId());
        m.put("organizationId", a.getOrganizationId());
        m.put("accountGroupId", a.getAccountGroupId());
        m.put("code", a.getCode());
        m.put("name", a.getName());
        m.put("accountType", a.getAccountType());
        m.put("controlAccount", a.isControlAccount());
        m.put("active", a.isActive());
        m.put("version", a.getVersion());
        return json(m);
    }

    private String json(Map<String, Object> snapshot) {
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize accounting audit snapshot", ex);
        }
    }
}
