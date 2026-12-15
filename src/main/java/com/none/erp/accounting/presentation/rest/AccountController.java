package com.none.erp.accounting.presentation.rest;

import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.application.service.AccountingService;
import com.none.erp.shared.application.dto.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounting/accounts")
public class AccountController {

    private final AccountingService service;

    public AccountController(AccountingService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('accounting:manage')")
    public ResponseEntity<AccountingDto.AccountResponse> createAccount(
            @Valid @RequestBody AccountingDto.CreateAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createAccount(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public AccountingDto.AccountResponse updateAccount(
            @PathVariable Long id, @Valid @RequestBody AccountingDto.UpdateAccountRequest request) {
        return service.updateAccount(id, request);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:read')")
    public AccountingDto.AccountResponse getAccount(@PathVariable Long id) {
        return service.getAccount(id);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public ResponseEntity<Void> deleteAccount(@PathVariable Long id) {
        service.deleteAccount(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping(value = "/export", produces = "text/csv")
    @PreAuthorize("hasAuthority('accounting:read')")
    public ResponseEntity<String> exportAccounts() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"accounts.csv\"")
                .body(service.exportAccountsCsv());
    }

    @GetMapping
    @PreAuthorize("hasAuthority('accounting:read')")
    public PageResponse<AccountingDto.AccountResponse> listAccounts(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listAccounts(page, size);
    }
}
