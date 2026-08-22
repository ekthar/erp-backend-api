package com.ruledbooks.erp.tax.presentation.rest;

import com.ruledbooks.erp.tax.application.dto.TaxDto;
import com.ruledbooks.erp.tax.application.service.TaxService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tax")
@Tag(name = "GST", description = "GST calculation and tax snapshots")
public class TaxController {
    private final TaxService service;
    public TaxController(TaxService service) { this.service = service; }
    @PostMapping("/calculate") @PreAuthorize("hasAuthority('tax:calculate')")
    public ResponseEntity<TaxDto.CalculateResponse> calculate(@Valid @RequestBody TaxDto.CalculateRequest request) { return ResponseEntity.ok(service.calculate(request)); }
}
