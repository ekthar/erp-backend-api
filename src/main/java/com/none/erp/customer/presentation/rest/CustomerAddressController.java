package com.none.erp.customer.presentation.rest;

import com.none.erp.customer.application.dto.CustomerDto;
import com.none.erp.customer.application.service.CustomerAddressService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

import java.util.List;

@RestController
@RequestMapping("/api/v1/customers/{customerId}/addresses")
@Tag(name = "Customer Addresses", description = "Address book management for a customer")
public class CustomerAddressController {

    private final CustomerAddressService service;

    public CustomerAddressController(CustomerAddressService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('customers:read')")
    public List<CustomerDto.AddressResponse> list(@PathVariable Long customerId) {
        return service.listAddresses(customerId);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('customers:update')")
    public ResponseEntity<CustomerDto.AddressResponse> create(
            @PathVariable Long customerId, @Valid @RequestBody CustomerDto.CreateAddressRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addAddress(customerId, request));
    }

    @PutMapping("/{addressId}")
    @PreAuthorize("hasAuthority('customers:update')")
    public CustomerDto.AddressResponse update(
            @PathVariable Long customerId,
            @PathVariable Long addressId,
            @Valid @RequestBody CustomerDto.UpdateAddressRequest request) {
        return service.updateAddress(customerId, addressId, request);
    }

    @DeleteMapping("/{addressId}")
    @PreAuthorize("hasAuthority('customers:update')")
    public ResponseEntity<Void> delete(
            @PathVariable Long customerId,
            @PathVariable Long addressId,
            @RequestParam Long expectedVersion) {
        service.deleteAddress(customerId, addressId, expectedVersion);
        return ResponseEntity.noContent().build();
    }
}
