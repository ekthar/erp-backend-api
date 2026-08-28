package com.none.erp.accounting.presentation.rest;

import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.application.service.AccountingService;
import com.none.erp.accounting.application.service.PostingRuleService;
import com.none.erp.accounting.application.service.ReceivablesPayablesService;
import com.none.erp.shared.application.dto.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/accounting")
public class AccountingController {

    private final AccountingService service;
    private final PostingRuleService postingRules;
    private final ReceivablesPayablesService subLedgers;

    public AccountingController(AccountingService service, PostingRuleService postingRules,
                               ReceivablesPayablesService subLedgers) {
        this.service = service;
        this.postingRules = postingRules;
        this.subLedgers = subLedgers;
    }

    // --- Account groups -------------------------------------------------------

    @PostMapping("/account-groups")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public ResponseEntity<AccountingDto.AccountGroupResponse> createGroup(
            @Valid @RequestBody AccountingDto.CreateAccountGroupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createGroup(request));
    }

    @PutMapping("/account-groups/{id}")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public AccountingDto.AccountGroupResponse updateGroup(
            @PathVariable Long id, @Valid @RequestBody AccountingDto.UpdateAccountGroupRequest request) {
        return service.updateGroup(id, request);
    }

    @GetMapping("/account-groups/{id}")
    @PreAuthorize("hasAuthority('accounting:read')")
    public AccountingDto.AccountGroupResponse getGroup(@PathVariable Long id) {
        return service.getGroup(id);
    }

    @GetMapping("/account-groups")
    @PreAuthorize("hasAuthority('accounting:read')")
    public PageResponse<AccountingDto.AccountGroupResponse> listGroups(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listGroups(page, size);
    }

    // --- Accounts -------------------------------------------------------------

    @PostMapping("/accounts")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public ResponseEntity<AccountingDto.AccountResponse> createAccount(
            @Valid @RequestBody AccountingDto.CreateAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createAccount(request));
    }

    @PutMapping("/accounts/{id}")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public AccountingDto.AccountResponse updateAccount(
            @PathVariable Long id, @Valid @RequestBody AccountingDto.UpdateAccountRequest request) {
        return service.updateAccount(id, request);
    }

    @GetMapping("/accounts/{id}")
    @PreAuthorize("hasAuthority('accounting:read')")
    public AccountingDto.AccountResponse getAccount(@PathVariable Long id) {
        return service.getAccount(id);
    }

    @GetMapping("/accounts")
    @PreAuthorize("hasAuthority('accounting:read')")
    public PageResponse<AccountingDto.AccountResponse> listAccounts(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listAccounts(page, size);
    }

    // --- Journal entries ------------------------------------------------------

    @PostMapping("/journal-entries")
    @PreAuthorize("hasAuthority('accounting:post')")
    public ResponseEntity<AccountingDto.JournalEntryResponse> postJournal(
            @Valid @RequestBody AccountingDto.PostJournalRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.postJournal(request));
    }

    @GetMapping("/journal-entries/{id}")
    @PreAuthorize("hasAuthority('accounting:read')")
    public AccountingDto.JournalEntryResponse getJournalEntry(@PathVariable Long id) {
        return service.getJournalEntry(id);
    }

    @GetMapping("/journal-entries")
    @PreAuthorize("hasAuthority('accounting:read')")
    public PageResponse<AccountingDto.JournalEntryResponse> listJournalEntries(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listJournalEntries(page, size);
    }

    // --- Posting rules --------------------------------------------------------

    @PostMapping("/posting-rules")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public ResponseEntity<AccountingDto.PostingRuleResponse> createPostingRule(
            @Valid @RequestBody AccountingDto.CreatePostingRuleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(postingRules.create(request));
    }

    @PutMapping("/posting-rules/{id}")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public AccountingDto.PostingRuleResponse updatePostingRule(
            @PathVariable Long id, @Valid @RequestBody AccountingDto.UpdatePostingRuleRequest request) {
        return postingRules.update(id, request);
    }

    @GetMapping("/posting-rules/{id}")
    @PreAuthorize("hasAuthority('accounting:read')")
    public AccountingDto.PostingRuleResponse getPostingRule(@PathVariable Long id) {
        return postingRules.get(id);
    }

    @GetMapping("/posting-rules")
    @PreAuthorize("hasAuthority('accounting:read')")
    public List<AccountingDto.PostingRuleResponse> listPostingRules(
            @RequestParam(required = false) String sourceType) {
        return postingRules.list(sourceType);
    }

    // --- Receivables ----------------------------------------------------------

    @GetMapping("/receivables")
    @PreAuthorize("hasAuthority('accounting:read')")
    public PageResponse<AccountingDto.SubLedgerEntryResponse> listReceivables(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return subLedgers.listReceivables(page, size);
    }

    @GetMapping("/receivables/aging")
    @PreAuthorize("hasAuthority('accounting:read')")
    public AccountingDto.AgingReportResponse receivablesAging(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return subLedgers.receivablesAging(asOf);
    }

    @GetMapping("/receivables/parties/{customerId}")
    @PreAuthorize("hasAuthority('accounting:read')")
    public AccountingDto.PartyBalanceResponse receivableBalance(@PathVariable Long customerId) {
        return subLedgers.receivableBalance(customerId);
    }

    // --- Payables -------------------------------------------------------------

    @GetMapping("/payables")
    @PreAuthorize("hasAuthority('accounting:read')")
    public PageResponse<AccountingDto.SubLedgerEntryResponse> listPayables(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return subLedgers.listPayables(page, size);
    }

    @GetMapping("/payables/aging")
    @PreAuthorize("hasAuthority('accounting:read')")
    public AccountingDto.AgingReportResponse payablesAging(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return subLedgers.payablesAging(asOf);
    }

    @GetMapping("/payables/parties/{supplierId}")
    @PreAuthorize("hasAuthority('accounting:read')")
    public AccountingDto.PartyBalanceResponse payableBalance(@PathVariable Long supplierId) {
        return subLedgers.payableBalance(supplierId);
    }

    // --- Trial balance --------------------------------------------------------

    @GetMapping("/trial-balance")
    @PreAuthorize("hasAuthority('accounting:read')")
    public AccountingDto.TrialBalanceResponse trialBalance(
            @RequestParam @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("Trial balance end date must not precede start date");
        }
        return service.trialBalance(from, to);
    }
}
