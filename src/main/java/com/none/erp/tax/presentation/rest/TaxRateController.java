package com.none.erp.tax.presentation.rest;

import com.none.erp.tax.application.dto.TaxDto;
import com.none.erp.tax.application.service.TaxConfigurationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tax/rates")
@Tag(name = "GST Rates", description = "GST rate configuration")
public class TaxRateController {

    private final TaxConfigurationService taxConfigurationService;

    public TaxRateController(TaxConfigurationService taxConfigurationService) {
        this.taxConfigurationService = taxConfigurationService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('tax-config:write')")
    public ResponseEntity<TaxDto.RateResponse> createRate(
            @Valid @RequestBody TaxDto.RateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taxConfigurationService.createRate(request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('tax-config:read')")
    public ResponseEntity<List<TaxDto.RateResponse>> rates(
            @RequestParam(required = false) Long categoryId) {
        return ResponseEntity.ok(taxConfigurationService.rates(categoryId));
    }
}
