package com.none.erp.image.application.service;

import com.none.erp.image.application.dto.ProductImageDto;
import com.none.erp.image.domain.exception.ProductImageExceptions;
import com.none.erp.image.domain.model.ProductImage;
import com.none.erp.image.domain.repository.ProductImageRepository;
import com.none.erp.image.infrastructure.storage.s3.S3ImageStorage;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import com.none.erp.shared.domain.type.ActionType;

@Service
public class ProductImageService {

    private static final String IMAGE_PREFIX = "image/";
    private static final int MAX_FILENAME_LENGTH = 100;

    private final ProductImageRepository imageRepository;
    private final S3ImageStorage imageStorage;
    private final AuditLogWriter auditLogWriter;

    public ProductImageService(
            ProductImageRepository imageRepository,
            S3ImageStorage imageStorage,
            AuditLogWriter auditLogWriter
    ) {
        this.imageRepository = imageRepository;
        this.imageStorage = imageStorage;
        this.auditLogWriter = auditLogWriter;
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
        if (displayOrder < 0) {
            throw new ProductImageExceptions.InvalidUpload("Display order must not be negative");
        }

        byte[] content = readUpload(file);
        validateUpload(file, content);

        String objectKey = buildObjectKey(organizationId, productId, file.getOriginalFilename());
        String uri = imageStorage.uriFor(objectKey);

        imageStorage.put(objectKey, content, file.getContentType());

        if (primary) {
            imageRepository.demotePrimary(productId, organizationId);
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
            ProductImage saved = imageRepository.create(image, organizationId);
            auditLogWriter.write(
                    organizationId,
                    currentUserId(),
                    "PRODUCT_IMAGE",
                    saved.getId(),
                    ActionType.CREATE.name(),
                    null,
                    image.getObjectKey()
            );
            return mapToResponse(saved);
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

        if (request.primary()) {
            imageRepository.demotePrimary(productId, organizationId);
        }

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
                .map(saved -> {
                    auditLogWriter.write(
                            organizationId,
                            currentUserId(),
                            "PRODUCT_IMAGE",
                            saved.getId(),
                            ActionType.UPDATE.name(),
                            existing.getObjectKey(),
                            saved.getObjectKey()
                    );
                    return mapToResponse(saved);
                })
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

        if (existing.getObjectKey() != null && !existing.getObjectKey().isBlank()) {
            imageStorage.delete(existing.getObjectKey());
        }

        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "PRODUCT_IMAGE",
                existing.getId(),
                ActionType.DELETE.name(),
                existing.getObjectKey(),
                null
        );
    }

    private void requireProduct(Long productId, Long organizationId) {
        if (!imageRepository.productExists(productId, organizationId)) {
            throw new ProductImageExceptions.ProductNotFound(productId);
        }
    }

    private byte[] readUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ProductImageExceptions.InvalidUpload("Image file must not be empty");
        }
        if (file.getSize() > imageStorage.maxImageSizeBytes()) {
            throw new ProductImageExceptions.InvalidUpload("Image file exceeds the configured size limit");
        }

        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw new ProductImageExceptions.InvalidUpload("Unable to read the uploaded image");
        }
    }

    private void validateUpload(MultipartFile file, byte[] content) {
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new ProductImageExceptions.InvalidUpload("Only image uploads are supported");
        }

        boolean validSignature = switch (contentType.toLowerCase()) {
            case "image/png" -> startsWith(content, new byte[]{
                    (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
            });
            case "image/jpeg" -> startsWith(content, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
            case "image/gif" -> startsWith(content, new byte[]{0x47, 0x49, 0x46, 0x38});
            case "image/webp" -> startsWith(content, new byte[]{0x52, 0x49, 0x46, 0x46})
                    && content.length >= 12
                    && content[8] == 0x57
                    && content[9] == 0x45
                    && content[10] == 0x42
                    && content[11] == 0x50;
            default -> false;
        };

        if (!validSignature) {
            throw new ProductImageExceptions.InvalidUpload("Uploaded content does not match its image type");
        }
    }

    private boolean startsWith(byte[] content, byte[] signature) {
        if (content.length < signature.length) {
            return false;
        }

        for (int index = 0; index < signature.length; index++) {
            if (content[index] != signature[index]) {
                return false;
            }
        }
        return true;
    }

    private String buildObjectKey(
            Long organizationId,
            Long productId,
            String originalFilename
    ) {
        String filename = originalFilename == null ? "upload" : originalFilename;
        String safeFilename = filename.replaceAll("[^A-Za-z0-9._-]", "_");
        if (safeFilename.length() > MAX_FILENAME_LENGTH) {
            safeFilename = safeFilename.substring(safeFilename.length() - MAX_FILENAME_LENGTH);
        }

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

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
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
