package com.none.erp.category.presentation.rest;

import com.none.erp.category.application.dto.CategoryDto;
import com.none.erp.category.application.service.CategoryService;
import com.none.erp.shared.application.dto.PageResponse;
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
@RequestMapping("/api/v1/categories")
@Tag(name = "Categories", description = "Endpoints for managing organization product categories")
public class CategoryController {

    private final CategoryService service;

    public CategoryController(CategoryService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('categories:create')")
    public ResponseEntity<CategoryDto.CategoryResponse> create(
            @Valid @RequestBody CategoryDto.CreateCategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('categories:read')")
    public ResponseEntity<CategoryDto.CategoryResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(service.get(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('categories:access')")
    public ResponseEntity<PageResponse<CategoryDto.CategoryResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(service.list(page, size, search));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('categories:update')")
    public ResponseEntity<CategoryDto.CategoryResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody CategoryDto.UpdateCategoryRequest request) {
        return ResponseEntity.ok(service.update(id, request));
    }
}
