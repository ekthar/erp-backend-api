package com.jvjhs.erp.address.presentation.rest;

import com.jvjhs.erp.address.application.dto.AddressDto.*;
import com.jvjhs.erp.address.application.service.AddressService;
import com.jvjhs.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/addresses")
@Tag(name = "Address", description = "Endpoints for managing address records")
public class AddressController {

    private final AddressService addressService;

    public AddressController(AddressService addressService) {
        this.addressService = addressService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('addresses:create')")
    public ResponseEntity<AddressResponse> create(
            @RequestHeader(value = "X-Target-Organization-Id") Long targetOrganizationId,
            @Valid @RequestBody CreateAddressRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(addressService.createAddress(targetOrganizationId, request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('addresses:read')")
    public ResponseEntity<AddressResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(addressService.getAddressById(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('addresses:read')")
    public ResponseEntity<PageResponse<AddressResponse>> getAll(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(addressService.getAllAddresses(search, page, size));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('addresses:update')")
    public ResponseEntity<AddressResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateAddressRequest request) {
        return ResponseEntity.ok(addressService.updateAddress(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('addresses:delete')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        addressService.deleteAddress(id);
        return ResponseEntity.noContent().build();
    }
}