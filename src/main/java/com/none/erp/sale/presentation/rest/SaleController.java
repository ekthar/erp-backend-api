package com.none.erp.sale.presentation.rest;

import com.none.erp.sale.application.dto.SaleDto;
import com.none.erp.sale.application.service.SaleService;
import com.none.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/sales")
@Tag(name = "Sales", description = "POS sales and sales history")
public class SaleController {

    private final SaleService saleService;

    public SaleController(SaleService saleService) {
        this.saleService = saleService;
    }

    @PostMapping
    @Operation(summary = "Create a POS sale draft")
    @PreAuthorize("hasAuthority('sales:create')")
    public ResponseEntity<SaleDto.SaleResponse> create(@Valid @RequestBody SaleDto.CreateSaleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(saleService.create(request));
    }

    @PostMapping("/{id}/complete")
    @Operation(summary = "Complete a POS sale and capture payment")
    @PreAuthorize("hasAuthority('sales:complete')")
    public ResponseEntity<SaleDto.CompletionResponse> complete(@PathVariable Long id,
                                         @Valid @RequestBody SaleDto.CompletionRequest request) {
        return ResponseEntity.ok(saleService.complete(id, request));
    }

    @PostMapping("/{id}/void")
    @Operation(summary = "Void a POS sale")
    @PreAuthorize("hasAuthority('sales:void')")
    public ResponseEntity<SaleDto.SaleResponse> voidSale(@PathVariable Long id,
                                         @Valid @RequestBody SaleDto.VoidRequest request) {
        return ResponseEntity.ok(saleService.voidSale(id, request));
    }

    @PostMapping("/{id}/recalculate")
    @Operation(summary = "Recalculate and persist authoritative totals and taxes for a draft sale")
    @PreAuthorize("hasAuthority('sales:recalculate')")
    public ResponseEntity<SaleDto.SaleResponse> recalculate(@PathVariable Long id,
                                            @Valid @RequestBody SaleDto.RecalculateRequest request) {
        return ResponseEntity.ok(saleService.recalculate(id, request.expectedVersion()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a POS sale")
    @PreAuthorize("hasAuthority('sales:read')")
    public ResponseEntity<SaleDto.SaleResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(saleService.get(id));
    }

    @GetMapping
    @Operation(summary = "Search sales history")
    @PreAuthorize("hasAuthority('sales:access')")
    public ResponseEntity<PageResponse<SaleDto.SaleResponse>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long storeId,
            @RequestParam(required = false) Long registerId,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) LocalDate businessDate,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) @Min(1) Long afterId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        // Keyset (cursor) mode: afterId selects rows with id < afterId ordered by id DESC;
        // totals are unknown (totalElements = -1). Without afterId the classic page/size
        // offset path is preserved unchanged.
        if (afterId != null) {
            return ResponseEntity.ok(
                    saleService.list(status, storeId, registerId, employeeId, businessDate, search, afterId, size));
        }
        return ResponseEntity.ok(saleService.list(status, storeId, registerId, employeeId, businessDate, search, page, size));
    }
}
