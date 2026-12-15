package com.none.erp.organization.businessunit.presentation.rest;

import com.none.erp.organization.businessunit.application.dto.BusinessUnitDto.*;
import com.none.erp.organization.businessunit.application.service.BusinessUnitService;
import com.none.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Business unit endpoints: a franchise/multi-brand layer inside one organization.
 * Read endpoints require {@code org:business-units:read}, mutating endpoints require
 * {@code org:business-units:manage} (seeded for SUPERADMIN + ORGADMIN in V567).
 */
@RestController
@RequestMapping("/api/v1/organizations/business-units")
@Tag(name = "Business Units",
        description = "Franchise/multi-brand groupings of stores inside one organization")
public class BusinessUnitController {

    private final BusinessUnitService businessUnitService;

    public BusinessUnitController(BusinessUnitService businessUnitService) {
        this.businessUnitService = businessUnitService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('org:business-units:manage')")
    public ResponseEntity<BusinessUnitResponse> create(
            @RequestHeader(value = "X-Target-Organization-Id", required = false) Long targetOrganizationId,
            @Valid @RequestBody CreateBusinessUnitRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(businessUnitService.createBusinessUnit(targetOrganizationId, request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('org:business-units:read')")
    public ResponseEntity<BusinessUnitResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(businessUnitService.getBusinessUnit(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('org:business-units:read')")
    public ResponseEntity<PageResponse<BusinessUnitResponse>> getAll(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(businessUnitService.getAllBusinessUnits(search, page, size));
    }

    @GetMapping("/tree")
    @PreAuthorize("hasAuthority('org:business-units:read')")
    public ResponseEntity<List<BusinessUnitTreeNode>> getTree() {
        return ResponseEntity.ok(businessUnitService.getBusinessUnitTree());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('org:business-units:manage')")
    public ResponseEntity<BusinessUnitResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateBusinessUnitRequest request) {
        return ResponseEntity.ok(businessUnitService.updateBusinessUnit(id, request));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('org:business-units:manage')")
    public ResponseEntity<BusinessUnitResponse> activate(
            @PathVariable Long id,
            @Valid @RequestBody BusinessUnitStatusRequest request) {
        return ResponseEntity.ok(businessUnitService.activateBusinessUnit(id, request));
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('org:business-units:manage')")
    public ResponseEntity<BusinessUnitResponse> deactivate(
            @PathVariable Long id,
            @Valid @RequestBody BusinessUnitStatusRequest request) {
        return ResponseEntity.ok(businessUnitService.deactivateBusinessUnit(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('org:business-units:manage')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        businessUnitService.deleteBusinessUnit(id);
        return ResponseEntity.noContent().build();
    }
}
