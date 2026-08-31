package com.none.erp.tax.presentation.rest;

import com.none.erp.tax.application.dto.TaxDto;
import com.none.erp.tax.application.service.TaxService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tax")
@Tag(name = "GST", description = "GST calculation")
public class TaxController {

    private final TaxService taxService;

    public TaxController(TaxService taxService) {
        this.taxService = taxService;
    }

    @PostMapping("/calculate")
    @PreAuthorize("hasAuthority('tax:calculate')")
    public ResponseEntity<TaxDto.CalculateResponse> calculate(
            @Valid @RequestBody TaxDto.CalculateRequest request) {
        return ResponseEntity.ok(taxService.calculate(request));
    }
}
