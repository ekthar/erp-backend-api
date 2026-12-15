package com.none.erp.accounting.presentation.rest;

import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.application.service.AccountingService;
import com.none.erp.shared.application.dto.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/accounting/journal-entries")
public class JournalEntryController {

    private final AccountingService service;

    public JournalEntryController(AccountingService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('accounting:post')")
    public ResponseEntity<AccountingDto.JournalEntryResponse> postJournal(
            @Valid @RequestBody AccountingDto.PostJournalRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.postJournal(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:read')")
    public AccountingDto.JournalEntryResponse getJournalEntry(@PathVariable Long id) {
        return service.getJournalEntry(id);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('accounting:read')")
    public PageResponse<AccountingDto.JournalEntryResponse> listJournalEntries(
            @RequestParam(required = false) Long afterId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        // Keyset (cursor) mode: afterId selects entries with id < afterId ordered by id DESC
        // (totalElements = -1, totals unknown). Without afterId the page/size offset path is
        // preserved unchanged.
        if (afterId != null) {
            return service.listJournalEntries(afterId, size);
        }
        return service.listJournalEntries(page, size);
    }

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
