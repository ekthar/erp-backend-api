package com.none.erp.accounting.presentation.rest;

import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.application.service.AccountingService;
import com.none.erp.shared.application.dto.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounting/account-groups")
public class AccountGroupController {

    private final AccountingService service;

    public AccountGroupController(AccountingService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('accounting:manage')")
    public ResponseEntity<AccountingDto.AccountGroupResponse> createGroup(
            @Valid @RequestBody AccountingDto.CreateAccountGroupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createGroup(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public AccountingDto.AccountGroupResponse updateGroup(
            @PathVariable Long id, @Valid @RequestBody AccountingDto.UpdateAccountGroupRequest request) {
        return service.updateGroup(id, request);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:read')")
    public AccountingDto.AccountGroupResponse getGroup(@PathVariable Long id) {
        return service.getGroup(id);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('accounting:read')")
    public PageResponse<AccountingDto.AccountGroupResponse> listGroups(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listGroups(page, size);
    }
}
