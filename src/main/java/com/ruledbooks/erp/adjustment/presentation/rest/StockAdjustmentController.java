package com.ruledbooks.erp.adjustment.presentation.rest;

import com.ruledbooks.erp.adjustment.application.dto.StockAdjustmentDto;
import com.ruledbooks.erp.adjustment.application.service.StockAdjustmentService;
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
@RequestMapping("/api/v1/stock-adjustments")
@Tag(name = "Stock Adjustments", description = "Draft and approval inventory adjustment endpoints")
public class StockAdjustmentController {

    private final StockAdjustmentService adjustmentService;

    public StockAdjustmentController(StockAdjustmentService adjustmentService) {
        this.adjustmentService = adjustmentService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('stock-adjustments:create')")
    public ResponseEntity<StockAdjustmentDto.Response> create(
            @Valid @RequestBody StockAdjustmentDto.CreateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(adjustmentService.create(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('stock-adjustments:read')")
    public ResponseEntity<StockAdjustmentDto.Response> getById(@PathVariable Long id) {
        return ResponseEntity.ok(adjustmentService.get(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('stock-adjustments:access')")
    public ResponseEntity<PageResponse<StockAdjustmentDto.Response>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(adjustmentService.list(page, size));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('stock-adjustments:update')")
    public ResponseEntity<StockAdjustmentDto.Response> update(
            @PathVariable Long id,
            @Valid @RequestBody StockAdjustmentDto.UpdateRequest request
    ) {
        return ResponseEntity.ok(adjustmentService.update(id, request));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('stock-adjustments:approve')")
    public ResponseEntity<StockAdjustmentDto.Response> approve(
            @PathVariable Long id,
            @Valid @RequestBody StockAdjustmentDto.ApprovalRequest request
    ) {
        return ResponseEntity.ok(adjustmentService.approve(id, request));
    }
}
