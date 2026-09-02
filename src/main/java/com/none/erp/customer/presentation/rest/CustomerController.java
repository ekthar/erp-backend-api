package com.none.erp.customer.presentation.rest;

import com.none.erp.customer.application.dto.CustomerDto;
import com.none.erp.customer.application.service.CustomerService;
import com.none.erp.shared.application.dto.PageResponse;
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
@RequestMapping("/api/v1/customers")
@Tag(name = "Customers", description = "Customer master data and lifecycle management")
public class CustomerController {

    private final CustomerService service;

    public CustomerController(CustomerService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('customers:create')")
    public ResponseEntity<CustomerDto.CustomerResponse> create(
            @Valid @RequestBody CustomerDto.CreateCustomerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('customers:access')")
    public ResponseEntity<PageResponse<CustomerDto.CustomerResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.list(search, active, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('customers:read')")
    public ResponseEntity<CustomerDto.CustomerResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('customers:update')")
    public ResponseEntity<CustomerDto.CustomerResponse> update(
            @PathVariable Long id, @Valid @RequestBody CustomerDto.UpdateCustomerRequest request) {
        return ResponseEntity.ok(service.update(id, request));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('customers:activate')")
    public ResponseEntity<CustomerDto.CustomerResponse> activate(
            @PathVariable Long id, @Valid @RequestBody CustomerDto.StatusChangeRequest request) {
        return ResponseEntity.ok(service.changeStatus(id, true, request));
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('customers:deactivate')")
    public ResponseEntity<CustomerDto.CustomerResponse> deactivate(
            @PathVariable Long id, @Valid @RequestBody CustomerDto.StatusChangeRequest request) {
        return ResponseEntity.ok(service.changeStatus(id, false, request));
    }
}
