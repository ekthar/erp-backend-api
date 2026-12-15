package com.none.erp.tax.presentation.rest;

import com.none.erp.tax.application.dto.TaxDto;
import com.none.erp.tax.application.service.TaxConfigurationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tax/categories")
@Tag(name = "GST Categories", description = "GST category masters")
public class TaxCategoryController {

    private final TaxConfigurationService taxConfigurationService;

    public TaxCategoryController(TaxConfigurationService taxConfigurationService) {
        this.taxConfigurationService = taxConfigurationService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('tax-config:write')")
    public ResponseEntity<TaxDto.CategoryResponse> createCategory(
            @Valid @RequestBody TaxDto.CategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taxConfigurationService.createCategory(request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('tax-config:read')")
    public ResponseEntity<List<TaxDto.CategoryResponse>> categories() {
        return ResponseEntity.ok(taxConfigurationService.categories());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('tax-config:write')")
    public ResponseEntity<Void> deactivateCategory(
            @PathVariable Long id,
            @RequestParam Long expectedVersion) {
        taxConfigurationService.deactivateCategory(id, expectedVersion);
        return ResponseEntity.noContent().build();
    }
}
