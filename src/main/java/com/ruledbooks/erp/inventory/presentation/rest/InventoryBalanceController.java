package com.ruledbooks.erp.inventory.presentation.rest;

import com.ruledbooks.erp.inventory.application.dto.InventoryDto;
import com.ruledbooks.erp.inventory.application.service.InventoryBalanceService;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory/balances")
@Tag(name = "Inventory Balances", description = "Read-only inventory balance endpoints")
public class InventoryBalanceController {

    private final InventoryBalanceService balanceService;

    public InventoryBalanceController(InventoryBalanceService balanceService) {
        this.balanceService = balanceService;
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('inventory-balances:read')")
    public ResponseEntity<InventoryDto.BalanceResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(balanceService.get(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('inventory-balances:access')")
    public ResponseEntity<PageResponse<InventoryDto.BalanceResponse>> list(
            @RequestParam Long warehouseId,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Long productBatchId,
            @RequestParam(required = false) Long productUnitId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(
                balanceService.list(
                        warehouseId,
                        productId,
                        productBatchId,
                        productUnitId,
                        page,
                        size
                )
        );
    }
}
