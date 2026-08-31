package com.none.erp.pricing.presentation.rest;

import com.none.erp.pricing.application.dto.PricingDto;
import com.none.erp.pricing.application.service.PricingService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/pricing")
@Tag(name = "Pricing Calculation", description = "Centralized price calculation and resolution")
public class PricingCalculationController {

    private final PricingService service;

    public PricingCalculationController(PricingService service) {
        this.service = service;
    }

    @PostMapping("/calculate")
    @PreAuthorize("hasAuthority('pricing:calculate')")
    public ResponseEntity<PricingDto.CalculateResponse> calculate(
            @Valid @RequestBody PricingDto.CalculateRequest request) {
        return ResponseEntity.ok(service.calculate(request));
    }

    @PostMapping("/resolve")
    @PreAuthorize("hasAuthority('pricing:calculate')")
    public ResponseEntity<PricingDto.ResolveResponse> resolve(
            @Valid @RequestBody PricingDto.ResolveRequest request) {
        return ResponseEntity.ok(service.resolve(request));
    }
}
