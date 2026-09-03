package com.none.erp.supplier.presentation.rest;

import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.supplier.application.dto.SupplierDto;
import com.none.erp.supplier.application.service.SupplierService;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@RequestMapping("/api/v1/suppliers")
@Tag(name = "Suppliers", description = "Supplier master data and lifecycle management")
public class SupplierController {

    private final SupplierService service;

    public SupplierController(SupplierService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('suppliers:create')")
    public ResponseEntity<SupplierDto.SupplierResponse> create(
            @Valid @RequestBody SupplierDto.CreateSupplierRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('suppliers:access')")
    public ResponseEntity<PageResponse<SupplierDto.SupplierResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.list(search, active, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('suppliers:read')")
    public ResponseEntity<SupplierDto.SupplierResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('suppliers:update')")
    public ResponseEntity<SupplierDto.SupplierResponse> update(
            @PathVariable Long id, @Valid @RequestBody SupplierDto.UpdateSupplierRequest request) {
        return ResponseEntity.ok(service.update(id, request));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('suppliers:activate')")
    public ResponseEntity<SupplierDto.SupplierResponse> activate(
            @PathVariable Long id, @Valid @RequestBody SupplierDto.StatusChangeRequest request) {
        return ResponseEntity.ok(service.changeStatus(id, true, request));
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('suppliers:deactivate')")
    public ResponseEntity<SupplierDto.SupplierResponse> deactivate(
            @PathVariable Long id, @Valid @RequestBody SupplierDto.StatusChangeRequest request) {
        return ResponseEntity.ok(service.changeStatus(id, false, request));
    }
}
