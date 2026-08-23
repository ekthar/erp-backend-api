package com.jvjhs.erp.register.presentation.rest;

import com.jvjhs.erp.register.application.dto.RegisterDto.*;
import com.jvjhs.erp.register.application.service.RegisterService;
import com.jvjhs.erp.shared.application.dto.PageResponse;
import com.jvjhs.erp.shared.infrastructure.security.CurrentUserContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/registers")
@Tag(name = "Registers", description = "Endpoints for managing registers")
public class RegisterController {

    private final RegisterService registerService;

    public RegisterController(RegisterService registerService) {
        this.registerService = registerService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('registers:create')")
    public ResponseEntity<RegisterResponse> create(
            @RequestHeader("X-Target-organization-Id") Long targetOrganizationId,
            @Valid @RequestBody CreateRegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(registerService.createRegister(targetOrganizationId, request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('registers:read')")
    public ResponseEntity<RegisterResponse> getById(
            @RequestHeader("X-Store-Id") Long storeId,
            @PathVariable Long id) {
        return ResponseEntity.ok(registerService.getRegisterById(id, storeId));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('registers:read')")
    public ResponseEntity<PageResponse<RegisterResponse>> getAll(
            @RequestHeader("X-Store-Id") Long storeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(registerService.getAllRegisters(storeId, page, size));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('registers:update')")
    public ResponseEntity<RegisterResponse> update(
            @RequestHeader("X-Store-Id") Long storeId,
            @PathVariable Long id,
            @Valid @RequestBody UpdateRegisterRequest request) {
        return ResponseEntity.ok(registerService.updateRegister(id, storeId, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('registers:delete')")
    public ResponseEntity<Void> delete(
            @RequestHeader("X-Store-Id") Long storeId,
            @PathVariable Long id) {
        registerService.deleteRegister(id, storeId);
        return ResponseEntity.noContent().build();
    }
}