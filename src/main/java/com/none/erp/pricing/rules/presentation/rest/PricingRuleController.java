package com.none.erp.pricing.rules.presentation.rest;

import com.none.erp.pricing.rules.application.dto.PricingRuleDto;
import com.none.erp.pricing.rules.application.service.PricingRuleService;
import com.none.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Standalone condition -> action pricing rules engine (additive capability in
 * its own subpackage; the core pricing services are untouched).
 */
@RestController
@RequestMapping("/api/v1/pricing/rules")
@Tag(name = "Pricing Rules",
        description = "Condition -> action pricing rules: DSL CRUD, activation, preview evaluation, priority reorder")
public class PricingRuleController {

    private final PricingRuleService service;

    public PricingRuleController(PricingRuleService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('pricing:rules:manage')")
    public ResponseEntity<PricingRuleDto.RuleResponse> create(
            @Valid @RequestBody PricingRuleDto.CreateRuleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('pricing:rules:read')")
    public ResponseEntity<PageResponse<PricingRuleDto.RuleResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.list(page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('pricing:rules:read')")
    public ResponseEntity<PricingRuleDto.RuleResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('pricing:rules:manage')")
    public ResponseEntity<PricingRuleDto.RuleResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody PricingRuleDto.UpdateRuleRequest request) {
        return ResponseEntity.ok(service.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('pricing:rules:manage')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/status")
    @PreAuthorize("hasAuthority('pricing:rules:manage')")
    public ResponseEntity<PricingRuleDto.RuleResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody PricingRuleDto.UpdateStatusRequest request) {
        return ResponseEntity.ok(service.updateStatus(id, request));
    }

    @PostMapping("/preview")
    @PreAuthorize("hasAuthority('pricing:rules:read')")
    public ResponseEntity<PricingRuleDto.PreviewResponse> preview(
            @RequestBody(required = false) PricingRuleDto.PreviewRequest request) {
        return ResponseEntity.ok(service.preview(request));
    }

    @PostMapping("/reorder")
    @PreAuthorize("hasAuthority('pricing:rules:manage')")
    public ResponseEntity<List<PricingRuleDto.RuleResponse>> reorder(
            @Valid @RequestBody PricingRuleDto.ReorderRequest request) {
        return ResponseEntity.ok(service.reorder(request));
    }
}
