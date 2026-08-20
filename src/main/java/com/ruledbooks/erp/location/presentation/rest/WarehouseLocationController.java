package com.ruledbooks.erp.location.presentation.rest;

import com.ruledbooks.erp.location.application.dto.WarehouseLocationDto;
import com.ruledbooks.erp.location.application.service.WarehouseLocationService;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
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
@RequestMapping("/api/v1/warehouse-locations")
@Tag(name = "Warehouse Locations", description = "Endpoints for managing warehouse storage locations")
public class WarehouseLocationController {

    private final WarehouseLocationService locationService;

    public WarehouseLocationController(WarehouseLocationService locationService) {
        this.locationService = locationService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('warehouse-locations:create')")
    public ResponseEntity<WarehouseLocationDto.LocationResponse> create(
            @Valid @RequestBody WarehouseLocationDto.CreateLocationRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(locationService.create(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('warehouse-locations:read')")
    public ResponseEntity<WarehouseLocationDto.LocationResponse> getById(
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(locationService.get(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('warehouse-locations:access')")
    public ResponseEntity<PageResponse<WarehouseLocationDto.LocationResponse>> list(
            @RequestParam Long warehouseId,
            @RequestParam(required = false) Long parentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(locationService.list(warehouseId, parentId, page, size));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('warehouse-locations:update')")
    public ResponseEntity<WarehouseLocationDto.LocationResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody WarehouseLocationDto.UpdateLocationRequest request
    ) {
        return ResponseEntity.ok(locationService.update(id, request));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('warehouse-locations:activate')")
    public ResponseEntity<WarehouseLocationDto.LocationResponse> activate(
            @PathVariable Long id,
            @Valid @RequestBody WarehouseLocationDto.StatusChangeRequest request
    ) {
        return ResponseEntity.ok(locationService.changeStatus(id, true, request));
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('warehouse-locations:deactivate')")
    public ResponseEntity<WarehouseLocationDto.LocationResponse> deactivate(
            @PathVariable Long id,
            @Valid @RequestBody WarehouseLocationDto.StatusChangeRequest request
    ) {
        return ResponseEntity.ok(locationService.changeStatus(id, false, request));
    }
}
