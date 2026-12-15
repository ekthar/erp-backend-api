package com.none.erp.store.presentation.rest;

import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.store.application.dto.StoreDto.*;
import com.none.erp.store.application.service.StoreService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/stores")
@Tag(name = "Stores", description = "Endpoints for managing stores")
public class StoreController {

    private final StoreService storeService;

    public StoreController(StoreService storeService) {
        this.storeService = storeService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('stores:create')")
    public ResponseEntity<StoreResponse> create(
            @RequestHeader("X-Target-Organization-Id") Long targetOrganizationId,
            @Valid @RequestBody CreateStoreRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(storeService.createStore(targetOrganizationId, request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('stores:read')")
    public ResponseEntity<StoreResponse> getById(
            @PathVariable Long id) {
        return ResponseEntity.ok(storeService.getStoreById(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('stores:read')")
    public ResponseEntity<PageResponse<StoreResponse>> getAll(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long businessUnitId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(storeService.getAllStores(search, businessUnitId, page, size));
    }

    /** Additive assignment: body businessUnitId nullable (null unassigns). */
    @PutMapping("/{id}/business-unit")
    @PreAuthorize("hasAuthority('stores:update')")
    public ResponseEntity<StoreResponse> assignBusinessUnit(
            @PathVariable Long id,
            @Valid @RequestBody AssignBusinessUnitRequest request) {
        return ResponseEntity.ok(storeService.assignBusinessUnit(id, request.businessUnitId()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('stores:update')")
    public ResponseEntity<StoreResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateStoreRequest request) {
        return ResponseEntity.ok(storeService.updateStore(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('stores:remove')")
    public ResponseEntity<StoreResponse> remove(
            @PathVariable Long id,
            @Valid @RequestBody UpdateStoreRequest request) {
        storeService.deactivateStore(id);
        return ResponseEntity.noContent().build();
    }
}