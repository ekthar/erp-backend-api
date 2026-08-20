package com.ruledbooks.erp.warehouse.presentation.rest;

import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.warehouse.application.dto.WarehouseDto;
import com.ruledbooks.erp.warehouse.application.service.WarehouseService;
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
@RequestMapping("/api/v1/warehouses")
@Tag(name = "Warehouses", description = "Endpoints for managing organization warehouses")
public class WarehouseController {

    private final WarehouseService warehouseService;

    public WarehouseController(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('warehouses:create')")
    public ResponseEntity<WarehouseDto.WarehouseResponse> create(
            @Valid @RequestBody WarehouseDto.CreateWarehouseRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(warehouseService.create(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('warehouses:read')")
    public ResponseEntity<WarehouseDto.WarehouseResponse> getById(
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(warehouseService.get(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('warehouses:access')")
    public ResponseEntity<PageResponse<WarehouseDto.WarehouseResponse>> list(
            @RequestParam(required = false) Long storeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(warehouseService.list(storeId, page, size));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('warehouses:update')")
    public ResponseEntity<WarehouseDto.WarehouseResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody WarehouseDto.UpdateWarehouseRequest request
    ) {
        return ResponseEntity.ok(warehouseService.update(id, request));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('warehouses:activate')")
    public ResponseEntity<WarehouseDto.WarehouseResponse> activate(
            @PathVariable Long id,
            @Valid @RequestBody WarehouseDto.StatusChangeRequest request
    ) {
        return ResponseEntity.ok(warehouseService.changeStatus(id, true, request));
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('warehouses:deactivate')")
    public ResponseEntity<WarehouseDto.WarehouseResponse> deactivate(
            @PathVariable Long id,
            @Valid @RequestBody WarehouseDto.StatusChangeRequest request
    ) {
        return ResponseEntity.ok(warehouseService.changeStatus(id, false, request));
    }
}
