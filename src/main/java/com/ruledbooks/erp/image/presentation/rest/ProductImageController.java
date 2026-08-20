package com.ruledbooks.erp.image.presentation.rest;

import com.ruledbooks.erp.image.application.dto.ProductImageDto;
import com.ruledbooks.erp.image.application.service.ProductImageService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/products/{productId}/images")
@Tag(name = "Product Images", description = "Endpoints for managing product images")
public class ProductImageController {

    private final ProductImageService imageService;

    public ProductImageController(ProductImageService imageService) {
        this.imageService = imageService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('product-images:create')")
    public ResponseEntity<ProductImageDto.ProductImageResponse> upload(
            @PathVariable Long productId,
            @RequestPart("file") MultipartFile file,
            @RequestParam(defaultValue = "false") boolean primary,
            @RequestParam(defaultValue = "0") int displayOrder
    ) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(imageService.upload(productId, file, primary, displayOrder));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('product-images:read')")
    public ResponseEntity<List<ProductImageDto.ProductImageResponse>> list(
            @PathVariable Long productId
    ) {
        return ResponseEntity.ok(imageService.list(productId));
    }

    @PutMapping("/{imageId}")
    @PreAuthorize("hasAuthority('product-images:update')")
    public ResponseEntity<ProductImageDto.ProductImageResponse> updateMetadata(
            @PathVariable Long productId,
            @PathVariable Long imageId,
            @Valid @RequestBody ProductImageDto.UpdateImageRequest request
    ) {
        return ResponseEntity.ok(imageService.updateMetadata(productId, imageId, request));
    }

    @DeleteMapping("/{imageId}")
    @PreAuthorize("hasAuthority('product-images:delete')")
    public ResponseEntity<Void> delete(
            @PathVariable Long productId,
            @PathVariable Long imageId,
            @RequestParam Long expectedVersion
    ) {
        imageService.delete(productId, imageId, expectedVersion);
        return ResponseEntity.noContent().build();
    }
}
