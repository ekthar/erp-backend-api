package com.ruledbooks.erp.store.presentation.rest;

import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.store.application.dto.StoreDto.*;
import com.ruledbooks.erp.store.application.service.StoreService;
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
            @RequestHeader("X-Organization-Id") Long organizationId,
            @Valid @RequestBody CreateStoreRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(storeService.createStore(organizationId, request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('stores:read')")
    public ResponseEntity<StoreResponse> getById(
            @RequestHeader("X-Organization-Id") Long organizationId,
            @PathVariable Long id) {
        return ResponseEntity.ok(storeService.getStoreById(id, organizationId));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('stores:read')")
    public ResponseEntity<PageResponse<StoreResponse>> getAll(
            @RequestHeader("X-Organization-Id") Long organizationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(storeService.getAllStores(organizationId, page, size));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('stores:update')")
    public ResponseEntity<StoreResponse> update(
            @RequestHeader("X-Organization-Id") Long organizationId,
            @PathVariable Long id,
            @Valid @RequestBody UpdateStoreRequest request) {
        return ResponseEntity.ok(storeService.updateStore(id, organizationId, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('stores:remove')")
    public ResponseEntity<StoreResponse> remove(
            @RequestHeader("X-Organization-Id") Long organizationId,
            @PathVariable Long id,
            @Valid @RequestBody UpdateStoreRequest request) {
        storeService.deactivateStore(id, organizationId);
        return ResponseEntity.noContent().build();
    }
}