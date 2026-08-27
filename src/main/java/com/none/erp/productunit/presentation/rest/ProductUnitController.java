package com.none.erp.productunit.presentation.rest;

import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.productunit.application.dto.ProductUnitDto;
import com.none.erp.productunit.application.service.ProductUnitService;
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
@RequestMapping("/api/v1/product-units")
@Tag(name = "Product Units", description = "Endpoints for managing product units of measure")
public class ProductUnitController {

    private final ProductUnitService productUnitService;

    public ProductUnitController(ProductUnitService productUnitService) {
        this.productUnitService = productUnitService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('product-units:create')")
    public ResponseEntity<ProductUnitDto.ProductUnitResponse> create(
            @Valid @RequestBody ProductUnitDto.CreateProductUnitRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(productUnitService.create(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('product-units:read')")
    public ResponseEntity<ProductUnitDto.ProductUnitResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(productUnitService.get(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('product-units:access')")
    public ResponseEntity<PageResponse<ProductUnitDto.ProductUnitResponse>> getAll(
            @RequestParam Long productId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(productUnitService.list(productId, page, size));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('product-units:update')")
    public ResponseEntity<ProductUnitDto.ProductUnitResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody ProductUnitDto.UpdateProductUnitRequest request
    ) {
        return ResponseEntity.ok(productUnitService.update(id, request));
    }
}
