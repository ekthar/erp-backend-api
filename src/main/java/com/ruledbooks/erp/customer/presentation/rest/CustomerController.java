package com.ruledbooks.erp.customer.presentation.rest;

import com.ruledbooks.erp.customer.application.dto.CustomerDto;
import com.ruledbooks.erp.customer.application.service.CustomerService;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/customers")
@Tag(name = "Customers", description = "Customer, customer-group, credit, and address management")
public class CustomerController {
    private final CustomerService service;
    public CustomerController(CustomerService service) { this.service = service; }

    @PostMapping
    @PreAuthorize("hasAuthority('customers:create')")
    public ResponseEntity<CustomerDto.CustomerResponse> create(@Valid @RequestBody CustomerDto.CreateCustomerRequest request) { return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request)); }

    @GetMapping
    @PreAuthorize("hasAuthority('customers:access')")
    public ResponseEntity<PageResponse<CustomerDto.CustomerResponse>> list(@RequestParam(required = false) String search, @RequestParam(required = false) Boolean active, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) { return ResponseEntity.ok(service.list(search, active, page, size)); }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('customers:read')")
    public ResponseEntity<CustomerDto.CustomerResponse> get(@PathVariable Long id) { return ResponseEntity.ok(service.get(id)); }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('customers:update')")
    public ResponseEntity<CustomerDto.CustomerResponse> update(@PathVariable Long id, @Valid @RequestBody CustomerDto.UpdateCustomerRequest request) { return ResponseEntity.ok(service.update(id, request)); }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('customers:activate')")
    public ResponseEntity<CustomerDto.CustomerResponse> activate(@PathVariable Long id, @Valid @RequestBody CustomerDto.StatusChangeRequest request) { return ResponseEntity.ok(service.changeStatus(id, true, request)); }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('customers:deactivate')")
    public ResponseEntity<CustomerDto.CustomerResponse> deactivate(@PathVariable Long id, @Valid @RequestBody CustomerDto.StatusChangeRequest request) { return ResponseEntity.ok(service.changeStatus(id, false, request)); }

    @GetMapping("/{id}/addresses")
    @PreAuthorize("hasAuthority('customers:read')")
    public ResponseEntity<List<CustomerDto.AddressResponse>> addresses(@PathVariable Long id) { return ResponseEntity.ok(service.listAddresses(id)); }

    @PostMapping("/{id}/addresses")
    @PreAuthorize("hasAuthority('customers:update')")
    public ResponseEntity<CustomerDto.AddressResponse> addAddress(@PathVariable Long id, @Valid @RequestBody CustomerDto.CreateAddressRequest request) { return ResponseEntity.status(HttpStatus.CREATED).body(service.addAddress(id, request)); }

    @PutMapping("/{id}/addresses/{addressId}")
    @PreAuthorize("hasAuthority('customers:update')")
    public ResponseEntity<CustomerDto.AddressResponse> updateAddress(@PathVariable Long id, @PathVariable Long addressId, @Valid @RequestBody CustomerDto.UpdateAddressRequest request) { return ResponseEntity.ok(service.updateAddress(id, addressId, request)); }

    @DeleteMapping("/{id}/addresses/{addressId}")
    @PreAuthorize("hasAuthority('customers:update')")
    public ResponseEntity<Void> deleteAddress(@PathVariable Long id, @PathVariable Long addressId, @RequestParam Long expectedVersion) { service.deleteAddress(id, addressId, expectedVersion); return ResponseEntity.noContent().build(); }

    @PostMapping("/groups")
    @PreAuthorize("hasAuthority('customer-groups:create')")
    public ResponseEntity<CustomerDto.GroupResponse> createGroup(@Valid @RequestBody CustomerDto.CreateGroupRequest request) { return ResponseEntity.status(HttpStatus.CREATED).body(service.createGroup(request)); }

    @GetMapping("/groups")
    @PreAuthorize("hasAuthority('customer-groups:access')")
    public ResponseEntity<PageResponse<CustomerDto.GroupResponse>> listGroups(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) { return ResponseEntity.ok(service.listGroups(page, size)); }

    @GetMapping("/groups/{id}")
    @PreAuthorize("hasAuthority('customer-groups:read')")
    public ResponseEntity<CustomerDto.GroupResponse> getGroup(@PathVariable Long id) { return ResponseEntity.ok(service.getGroup(id)); }

    @PutMapping("/groups/{id}")
    @PreAuthorize("hasAuthority('customer-groups:update')")
    public ResponseEntity<CustomerDto.GroupResponse> updateGroup(@PathVariable Long id, @Valid @RequestBody CustomerDto.UpdateGroupRequest request) { return ResponseEntity.ok(service.updateGroup(id, request)); }
}
