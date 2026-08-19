package com.ruledbooks.erp.product.presentation.rest;

import com.ruledbooks.erp.product.application.dto.ProductDto.ChangeProductStatusRequest;
import com.ruledbooks.erp.product.application.dto.ProductDto.CreateProductRequest;
import com.ruledbooks.erp.product.application.dto.ProductDto.ProductResponse;
import com.ruledbooks.erp.product.application.dto.ProductDto.UpdateProductRequest;
import com.ruledbooks.erp.product.application.service.ProductService;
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
@RequestMapping("/api/v1/products")
@Tag(name = "Products", description = "Endpoints for managing organization products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('products:create')")
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody CreateProductRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(productService.createProduct(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('products:read')")
    public ResponseEntity<ProductResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(productService.getProductById(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('products:access')")
    public ResponseEntity<PageResponse<ProductResponse>> getAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active) {
        return ResponseEntity.ok(productService.getProducts(page, size, search, active));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('products:update')")
    public ResponseEntity<ProductResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateProductRequest request) {
        return ResponseEntity.ok(productService.updateProduct(id, request));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('products:activate')")
    public ResponseEntity<ProductResponse> activate(
            @PathVariable Long id,
            @Valid @RequestBody ChangeProductStatusRequest request) {
        return ResponseEntity.ok(productService.changeStatus(id, true, request.expectedVersion()));
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('products:deactivate')")
    public ResponseEntity<ProductResponse> deactivate(
            @PathVariable Long id,
            @Valid @RequestBody ChangeProductStatusRequest request) {
        return ResponseEntity.ok(productService.changeStatus(id, false, request.expectedVersion()));
    }
}
