package com.ruledbooks.erp.product.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruledbooks.erp.product.application.dto.ProductDto.CreateProductRequest;
import com.ruledbooks.erp.product.application.dto.ProductDto.ProductResponse;
import com.ruledbooks.erp.product.application.dto.ProductDto.UpdateProductRequest;
import com.ruledbooks.erp.product.domain.exception.ProductAlreadyExistsException;
import com.ruledbooks.erp.product.domain.model.Product;
import com.ruledbooks.erp.product.domain.repository.ProductRepository;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private AuditLogWriter auditLogWriter;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private ProductService productService;

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void createProductUsesAuthenticatedOrganizationAndDefaultsTrackingFlags() {
        CurrentUserContext.set(7L, 42L);
        when(productRepository.existsBySku("SKU-001")).thenReturn(false);
        when(productRepository.create(any(Product.class))).thenAnswer(invocation -> {
            Product product = invocation.getArgument(0);
            return new Product(
                    100L,
                    product.getOrganizationId(),
                    product.getSku(),
                    product.getName(),
                    product.getDescription(),
                    product.getProductType(),
                    product.isTrackBatch(),
                    product.isTrackSerial(),
                    product.isTrackExpiry(),
                    product.isActive(),
                    product.getVersion(),
                    product.getCreatedAt(),
                    product.getUpdatedAt()
            );
        });

        ProductResponse response = productService.createProduct(
                new CreateProductRequest(" SKU-001 ", " Latte ", " Coffee ", " STOCK", null, true, null)
        );

        assertThat(response.id()).isEqualTo(100L);
        assertThat(response.organizationId()).isEqualTo(42L);
        assertThat(response.sku()).isEqualTo("SKU-001");
        assertThat(response.name()).isEqualTo("Latte");
        assertThat(response.productType()).isEqualTo("STOCK");
        assertThat(response.trackBatch()).isFalse();
        assertThat(response.trackSerial()).isTrue();
        assertThat(response.trackExpiry()).isFalse();

        ArgumentCaptor<Product> productCaptor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).create(productCaptor.capture());
        assertThat(productCaptor.getValue().getOrganizationId()).isEqualTo(42L);
        verify(auditLogWriter).write(eq(42L), eq(7L), eq("PRODUCT"), eq(100L), eq("CREATE"), eq(null), any(String.class));
    }

    @Test
    void createProductRejectsDuplicateSkuBeforeInsert() {
        CurrentUserContext.set(7L, 42L);
        when(productRepository.existsBySku("SKU-001")).thenReturn(true);

        assertThatThrownBy(() -> productService.createProduct(
                new CreateProductRequest("SKU-001", "Latte", null, "STOCK", null, null, null)
        )).isInstanceOf(ProductAlreadyExistsException.class);

        verify(productRepository, never()).create(any(Product.class));
    }

    @Test
    void getProductScopesRepositoryLookupToAuthenticatedOrganization() {
        CurrentUserContext.set(7L, 42L);
        Product product = product(100L, 42L, 0L);
        when(productRepository.findByIdAndOrganizationId(100L, 42L)).thenReturn(Optional.of(product));

        ProductResponse response = productService.getProductById(100L);

        assertThat(response.organizationId()).isEqualTo(42L);
        verify(productRepository).findByIdAndOrganizationId(100L, 42L);
    }

    @Test
    void updateProductPassesExpectedVersionAndReturnsConflictWhenStale() {
        CurrentUserContext.set(7L, 42L);
        Product existing = product(100L, 42L, 3L);
        when(productRepository.findByIdAndOrganizationId(100L, 42L)).thenReturn(Optional.of(existing));
        when(productRepository.update(any(Product.class), eq(2L))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.updateProduct(
                100L,
                new UpdateProductRequest("New name", null, "STOCK", null, null, null, true, 2L)
        )).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("modified by another request");

        verify(productRepository).update(any(Product.class), eq(2L));
        verify(auditLogWriter, never()).write(any(), any(), any(), any(), any(), any(), any());
    }

    private Product product(Long id, Long organizationId, Long version) {
        OffsetDateTime now = OffsetDateTime.now();
        return new Product(
                id,
                organizationId,
                "SKU-001",
                "Latte",
                null,
                "STOCK",
                false,
                false,
                false,
                true,
                version,
                now,
                now
        );
    }
}
