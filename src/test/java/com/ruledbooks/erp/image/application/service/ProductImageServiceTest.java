package com.ruledbooks.erp.image.application.service;

import com.ruledbooks.erp.image.application.dto.ProductImageDto;
import com.ruledbooks.erp.image.domain.exception.ProductImageExceptions;
import com.ruledbooks.erp.image.domain.model.ProductImage;
import com.ruledbooks.erp.image.domain.repository.ProductImageRepository;
import com.ruledbooks.erp.image.infrastructure.storage.s3.S3ImageStorage;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductImageServiceTest {

    @Mock
    private ProductImageRepository imageRepository;

    @Mock
    private S3ImageStorage imageStorage;

    @Mock
    private AuditLogWriter auditLogWriter;

    @InjectMocks
    private ProductImageService imageService;

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void uploadStoresVerifiedPngAndAuditsMetadata() {
        CurrentUserContext.set(7L, 42L);
        byte[] pngSignature = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
        };
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "product.png",
                "image/png",
                pngSignature
        );

        when(imageRepository.productExists(100L, 42L)).thenReturn(true);
        when(imageStorage.maxImageSizeBytes()).thenReturn(10_000_000L);
        when(imageStorage.uriFor(any(String.class)))
                .thenReturn("https://cdn.example/products/100/product.png");
        when(imageRepository.create(any(ProductImage.class), eq(42L)))
                .thenAnswer(invocation -> {
                    ProductImage image = invocation.getArgument(0);
                    return new ProductImage(
                            200L,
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
                });

        ProductImageDto.ProductImageResponse response = imageService.upload(
                100L,
                file,
                true,
                0
        );

        assertThat(response.id()).isEqualTo(200L);
        assertThat(response.contentType()).isEqualTo("image/png");
        assertThat(response.primary()).isTrue();
        verify(imageStorage).put(any(String.class), eq(pngSignature), eq("image/png"));
        verify(auditLogWriter).write(
                eq(42L),
                eq(7L),
                eq("PRODUCT_IMAGE"),
                eq(200L),
                eq("CREATE"),
                eq(null),
                any(String.class)
        );
    }

    @Test
    void uploadRejectsContentThatDoesNotMatchItsDeclaredImageType() {
        CurrentUserContext.set(7L, 42L);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "product.png",
                "image/png",
                new byte[]{1, 2, 3}
        );

        when(imageRepository.productExists(100L, 42L)).thenReturn(true);
        when(imageStorage.maxImageSizeBytes()).thenReturn(10_000_000L);

        assertThatThrownBy(() -> imageService.upload(100L, file, false, 0))
                .isInstanceOf(ProductImageExceptions.InvalidUpload.class)
                .hasMessageContaining("does not match");
    }

    @Test
    void uploadRejectsNegativeDisplayOrder() {
        CurrentUserContext.set(7L, 42L);
        when(imageRepository.productExists(100L, 42L)).thenReturn(true);

        assertThatThrownBy(() -> imageService.upload(
                100L,
                new MockMultipartFile("file", "product.png", "image/png", new byte[]{1}),
                false,
                -1
        )).isInstanceOf(ProductImageExceptions.InvalidUpload.class)
                .hasMessageContaining("Display order");
    }
}
