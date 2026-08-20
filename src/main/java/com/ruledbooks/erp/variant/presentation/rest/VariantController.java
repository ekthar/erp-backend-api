package com.ruledbooks.erp.variant.presentation.rest;

import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.variant.application.dto.VariantDto;
import com.ruledbooks.erp.variant.application.service.VariantService;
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
@RequestMapping("/api/v1/variants")
@Tag(name = "Variants", description = "Endpoints for managing product variants")
public class VariantController {

    private final VariantService variantService;

    public VariantController(VariantService variantService) {
        this.variantService = variantService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('variants:create')")
    public ResponseEntity<VariantDto.VariantResponse> create(
            @Valid @RequestBody VariantDto.CreateVariantRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(variantService.create(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('variants:read')")
    public ResponseEntity<VariantDto.VariantResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(variantService.get(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('variants:access')")
    public ResponseEntity<PageResponse<VariantDto.VariantResponse>> getAll(
            @RequestParam Long productId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(variantService.list(productId, page, size));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('variants:update')")
    public ResponseEntity<VariantDto.VariantResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody VariantDto.UpdateVariantRequest request
    ) {
        return ResponseEntity.ok(variantService.update(id, request));
    }
}
