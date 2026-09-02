package com.none.erp.sale.presentation.rest;

import com.none.erp.sale.application.dto.SaleDto;
import com.none.erp.sale.application.service.SaleReturnService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sales")
@Tag(name = "Sale Returns", description = "Returns for completed POS sales")
public class SaleReturnController {

    private final SaleReturnService saleReturnService;

    public SaleReturnController(SaleReturnService saleReturnService) {
        this.saleReturnService = saleReturnService;
    }

    @PostMapping("/{id}/returns")
    @Operation(summary = "Create an immediate full or partial return for a completed POS sale")
    @PreAuthorize("hasAuthority('sales:return')")
    public ResponseEntity<SaleDto.ReturnResponse> createReturn(@PathVariable Long id,
                                                @Valid @RequestBody SaleDto.CreateReturnRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(saleReturnService.create(id, request));
    }
}
