package com.ruledbooks.erp.brand.presentation.rest;

import com.ruledbooks.erp.brand.application.dto.BrandDto;
import com.ruledbooks.erp.brand.application.service.BrandService;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/brands")
@Tag(name="Brands", description="Endpoints for managing organization product brands")
public class BrandController {
    private final BrandService service;
    public BrandController(BrandService service){this.service=service;}
    @PostMapping @PreAuthorize("hasAuthority('brands:create')") public ResponseEntity<BrandDto.BrandResponse> create(@Valid @RequestBody BrandDto.CreateBrandRequest request){return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));}
    @GetMapping("/{id}") @PreAuthorize("hasAuthority('brands:read')") public ResponseEntity<BrandDto.BrandResponse> get(@PathVariable Long id){return ResponseEntity.ok(service.get(id));}
    @GetMapping @PreAuthorize("hasAuthority('brands:access')") public ResponseEntity<PageResponse<BrandDto.BrandResponse>> list(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(required=false) String search){return ResponseEntity.ok(service.list(page,size,search));}
    @PutMapping("/{id}") @PreAuthorize("hasAuthority('brands:update')") public ResponseEntity<BrandDto.BrandResponse> update(@PathVariable Long id,@Valid @RequestBody BrandDto.UpdateBrandRequest request){return ResponseEntity.ok(service.update(id,request));}
}
