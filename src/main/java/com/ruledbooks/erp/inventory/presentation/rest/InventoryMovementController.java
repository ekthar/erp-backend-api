package com.ruledbooks.erp.inventory.presentation.rest;

import com.ruledbooks.erp.inventory.application.dto.InventoryDto;
import com.ruledbooks.erp.inventory.application.service.InventoryMovementService;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory/movements")
@Tag(name = "Inventory Movements", description = "Auditable inventory movement endpoints")
public class InventoryMovementController {

    private final InventoryMovementService movementService;

    public InventoryMovementController(InventoryMovementService movementService) {
        this.movementService = movementService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('inventory-movements:create')")
    public ResponseEntity<InventoryDto.PostMovementResponse> post(
            @Valid @RequestBody InventoryDto.CreateMovementRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(movementService.post(request));
    }

    @PostMapping("/{id}/reverse")
    @PreAuthorize("hasAuthority('inventory-movements:reverse')")
    public ResponseEntity<InventoryDto.PostMovementResponse> reverse(
            @PathVariable Long id,
            @Valid @RequestBody InventoryDto.ReversalRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(movementService.reverse(id, request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('inventory-movements:read')")
    public ResponseEntity<InventoryDto.MovementResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(movementService.get(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('inventory-movements:access')")
    public ResponseEntity<PageResponse<InventoryDto.MovementResponse>> list(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long productId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(movementService.list(warehouseId, productId, page, size));
    }
}
