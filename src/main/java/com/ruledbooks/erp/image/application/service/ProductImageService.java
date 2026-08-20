package com.ruledbooks.erp.image.application.service;

import com.ruledbooks.erp.image.application.dto.ProductImageDto;
import com.ruledbooks.erp.image.domain.exception.ProductImageExceptions;
import com.ruledbooks.erp.image.domain.model.ProductImage;
import com.ruledbooks.erp.image.domain.repository.ProductImageRepository;
import com.ruledbooks.erp.image.infrastructure.storage.s3.S3ImageStorage;
import com.ruledbooks.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class ProductImageService {

    private static final String IMAGE_PREFIX = "image/";

    private final ProductImageRepository imageRepository;
    private final S3ImageStorage imageStorage;

    public ProductImageService(
            ProductImageRepository imageRepository,
            S3ImageStorage imageStorage
    ) {
        this.imageRepository = imageRepository;
        this.imageStorage = imageStorage;
    }

    @Transactional
    public ProductImageDto.ProductImageResponse upload(
            Long productId,
            MultipartFile file,
            boolean primary,
            int displayOrder
    ) {
        Long organizationId = requiredOrganizationId();
        requireProduct(productId, organizationId);
        validateUpload(file);

        String objectKey = buildObjectKey(organizationId, productId, file.getOriginalFilename());
        String uri = imageStorage.uriFor(objectKey);

        try {
            imageStorage.put(objectKey, file.getBytes(), file.getContentType());
        } catch (IOException exception) {
            throw new ProductImageExceptions.InvalidUpload("Unable to read the uploaded image");
        }

        ProductImage image = new ProductImage(
                null,
                productId,
                uri,
                objectKey,
                file.getContentType(),
                file.getSize(),
                displayOrder,
                primary,
                0L,
                OffsetDateTime.now()
        );

        try {
            return mapToResponse(imageRepository.create(image, organizationId));
        } catch (RuntimeException exception) {
            imageStorage.delete(objectKey);
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public List<ProductImageDto.ProductImageResponse> list(Long productId) {
        Long organizationId = requiredOrganizationId();
        requireProduct(productId, organizationId);

        return imageRepository.findByProductId(productId, organizationId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional
    public ProductImageDto.ProductImageResponse updateMetadata(
            Long productId,
            Long id,
            ProductImageDto.UpdateImageRequest request
    ) {
        Long organizationId = requiredOrganizationId();
        requireProduct(productId, organizationId);
        ProductImage existing = imageRepository.findById(id, organizationId)
                .orElseThrow(() -> new ProductImageExceptions.NotFound(id));

        ProductImage changed = new ProductImage(
                existing.getId(),
                existing.getProductId(),
                existing.getUri(),
                existing.getObjectKey(),
                existing.getContentType(),
                existing.getFileSizeBytes(),
                request.displayOrder(),
                request.primary(),
                existing.getVersion(),
                existing.getCreatedAt()
        );

        return imageRepository.updateMetadata(
                        changed,
                        organizationId,
                        request.expectedVersion()
                )
                .map(this::mapToResponse)
                .orElseThrow(() -> new ProductImageExceptions.VersionConflict(id));
    }

    @Transactional
    public void delete(Long productId, Long id, Long expectedVersion) {
        Long organizationId = requiredOrganizationId();
        requireProduct(productId, organizationId);
        ProductImage existing = imageRepository.findById(id, organizationId)
                .orElseThrow(() -> new ProductImageExceptions.NotFound(id));

        if (!imageRepository.delete(id, organizationId, expectedVersion)) {
            throw new ProductImageExceptions.VersionConflict(id);
        }

        imageStorage.delete(existing.getObjectKey());
    }

    private void requireProduct(Long productId, Long organizationId) {
        if (!imageRepository.productExists(productId, organizationId)) {
            throw new ProductImageExceptions.ProductNotFound(productId);
        }
    }

    private void validateUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ProductImageExceptions.InvalidUpload("Image file must not be empty");
        }
        if (file.getSize() > imageStorage.maxImageSizeBytes()) {
            throw new ProductImageExceptions.InvalidUpload("Image file exceeds the configured size limit");
        }
        if (file.getContentType() == null || !file.getContentType().startsWith("image/")) {
            throw new ProductImageExceptions.InvalidUpload("Only image uploads are supported");
        }
    }

    private String buildObjectKey(
            Long organizationId,
            Long productId,
            String originalFilename
    ) {
        String filename = originalFilename == null ? "upload" : originalFilename;
        String safeFilename = filename.replaceAll("[^A-Za-z0-9._-]", "_");

        return IMAGE_PREFIX
                + organizationId
                + "/products/"
                + productId
                + "/"
                + UUID.randomUUID()
                + "-"
                + safeFilename;
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private ProductImageDto.ProductImageResponse mapToResponse(ProductImage image) {
        return new ProductImageDto.ProductImageResponse(
                image.getId(),
                image.getProductId(),
                image.getUri(),
                image.getObjectKey(),
                image.getContentType(),
                image.getFileSizeBytes(),
                image.getDisplayOrder(),
                image.isPrimary(),
                image.getVersion(),
                image.getCreatedAt()
        );
    }
}
