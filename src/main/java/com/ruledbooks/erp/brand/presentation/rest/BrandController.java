package com.ruledbooks.erp.brand.presentation.rest;

import com.ruledbooks.erp.brand.application.dto.BrandDto;
import com.ruledbooks.erp.brand.application.service.BrandService;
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
@RequestMapping("/api/v1/brands")
@Tag(name = "Brands", description = "Endpoints for managing organization product brands")
public class BrandController {

    private final BrandService brandService;

    public BrandController(BrandService brandService) {
        this.brandService = brandService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('brands:create')")
    public ResponseEntity<BrandDto.BrandResponse> create(@Valid @RequestBody BrandDto.CreateBrandRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(brandService.create(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('brands:read')")
    public ResponseEntity<BrandDto.BrandResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(brandService.get(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('brands:access')")
    public ResponseEntity<PageResponse<BrandDto.BrandResponse>> getAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(brandService.list(page, size, search));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('brands:update')")
    public ResponseEntity<BrandDto.BrandResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody BrandDto.UpdateBrandRequest request) {
        return ResponseEntity.ok(brandService.update(id, request));
    }
}