package com.none.erp.loyalty.presentation.rest;

import com.none.erp.loyalty.application.dto.LoyaltyDto;
import com.none.erp.loyalty.application.service.LoyaltyService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

@RestController
@RequestMapping("/api/v1/customers/{customerId}/loyalty")
@Tag(name = "Loyalty", description = "Customer loyalty accounts and point history")
public class LoyaltyController {

    private final LoyaltyService service;

    public LoyaltyController(LoyaltyService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('loyalty:create')")
    public ResponseEntity<LoyaltyDto.AccountResponse> create(
            @PathVariable Long customerId,
            @Valid @RequestBody LoyaltyDto.CreateAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createAccount(customerId, request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('loyalty:read')")
    public ResponseEntity<LoyaltyDto.AccountResponse> get(@PathVariable Long customerId) {
        return ResponseEntity.ok(service.getAccount(customerId));
    }

    @PostMapping("/adjustments")
    @PreAuthorize("hasAuthority('loyalty:adjust')")
    public ResponseEntity<LoyaltyDto.AccountResponse> adjust(
            @PathVariable Long customerId,
            @Valid @RequestBody LoyaltyDto.AdjustPointsRequest request) {
        return ResponseEntity.ok(service.adjust(customerId, request));
    }

    @GetMapping("/history")
    @PreAuthorize("hasAuthority('loyalty:read')")
    public ResponseEntity<LoyaltyDto.HistoryResponse> history(
            @PathVariable Long customerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.history(customerId, page, size));
    }
}
