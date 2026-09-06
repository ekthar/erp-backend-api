package com.none.erp.product.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.barcode.application.service.BarcodeService;
import com.none.erp.product.application.dto.ProductDto.CreateProductRequest;
import com.none.erp.product.application.dto.ProductDto.ProductResponse;
import com.none.erp.product.application.dto.ProductDto.UpdateProductRequest;
import com.none.erp.product.domain.exception.ProductAlreadyExistsException;
import com.none.erp.product.domain.exception.ProductNotFoundException;
import com.none.erp.product.domain.exception.ProductVersionConflictException;
import com.none.erp.product.domain.model.Product;
import com.none.erp.product.domain.repository.ProductRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.constant.SecurityConstants;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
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
    private BarcodeService barcodeService;

    @Mock
    private AuditLogWriter auditLogWriter;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private com.none.erp.outbox.application.OutboxEventAppender outboxEventAppender;

    @Mock
    private com.none.erp.shared.infrastructure.cache.ProductLookupCache productLookupCache;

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
                    product.getUpdatedAt(),
                    product.getCreatedBy(),
                    product.getUpdatedBy()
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
        )).isInstanceOf(ProductVersionConflictException.class)
                .hasMessageContaining("modified by another request");

        verify(productRepository).update(any(Product.class), eq(2L));
        verify(auditLogWriter, never()).write(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void getProductThrowsNotFoundWhenOutsideOrganizationScope() {
        CurrentUserContext.set(7L, 42L);
        when(productRepository.findByIdAndOrganizationId(999L, 42L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.getProductById(999L))
                .isInstanceOf(ProductNotFoundException.class);

        verify(productRepository).findByIdAndOrganizationId(999L, 42L);
    }

    @Test
    void listProductsAppliesSearchAndActiveFilterAndPagination() {
        CurrentUserContext.set(7L, 42L);
        Product first = product(100L, 42L, 0L);
        Product second = product(101L, 42L, 0L);
        when(productRepository.countByOrganizationId(42L, "latte", true)).thenReturn(2L);
        when(productRepository.findAllByOrganizationId(42L, 10, 0, "latte", true))
                .thenReturn(List.of(first, second));

        PageResponse<ProductResponse> page =
                productService.getProducts(0, 10, "latte", true);

        assertThat(page.content()).hasSize(2);
        assertThat(page.totalElements()).isEqualTo(2L);
        assertThat(page.page()).isZero();
        assertThat(page.totalPages()).isEqualTo(1);
        assertThat(page.isFirst()).isTrue();
        assertThat(page.isLast()).isTrue();

        verify(productRepository).countByOrganizationId(42L, "latte", true);
        verify(productRepository).findAllByOrganizationId(42L, 10, 0, "latte", true);
    }

    @Test
    void listProductsRejectsOversizedPages() {
        CurrentUserContext.set(7L, 42L);

        assertThatThrownBy(() -> productService.getProducts(0, 101, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Page size");

        verify(productRepository, never()).countByOrganizationId(any(), any(), any());
    }

    @Test
    void changeStatusDeactivatesAndAuditsTheTransition() {
        CurrentUserContext.set(7L, 42L);
        Product existing = product(100L, 42L, 3L);
        when(productRepository.findByIdAndOrganizationId(100L, 42L)).thenReturn(Optional.of(existing));
        when(productRepository.update(any(Product.class), eq(3L)))
                .thenAnswer(invocation -> Optional.of(
                        product(100L, 42L, 4L, false)));

        ProductResponse response = productService.changeStatus(100L, false, 3L);

        assertThat(response.isActive()).isFalse();
        verify(productRepository).update(any(Product.class), eq(3L));
        verify(auditLogWriter).write(eq(42L), eq(7L), eq("PRODUCT"), eq(100L), eq("DEACTIVATE"), any(String.class), any(String.class));
    }

    @Test
    void superadminCanUpdateProductFromAnotherOrganization() {
        CurrentUserContext.set(1L, 42L, List.of(SecurityConstants.ROLE_SUPER_ADMIN), null);
        Product existing = product(100L, 99L, 3L);
        Product saved = product(100L, 99L, 4L);
        when(productRepository.findByIdAndOrganizationId(100L, null)).thenReturn(Optional.of(existing));
        when(productRepository.update(any(Product.class), eq(3L))).thenReturn(Optional.of(saved));

        ProductResponse response = productService.updateProduct(100L,
                new UpdateProductRequest("Updated", null, "STOCK", null, null, null, true, 3L));

        assertThat(response.organizationId()).isEqualTo(99L);
        verify(productRepository).findByIdAndOrganizationId(100L, null);
        verify(productRepository).update(any(Product.class), eq(3L));
        verify(auditLogWriter).write(eq(99L), eq(1L), eq("PRODUCT"), eq(100L), eq("UPDATE"), any(), any());
    }

    @Test
    void createProductNormalizesAndValidatesProductType() {
        CurrentUserContext.set(7L, 42L);
        when(productRepository.existsBySku("SKU-002")).thenReturn(false);
        when(productRepository.create(any(Product.class))).thenAnswer(invocation -> {
            Product product = invocation.getArgument(0);
            return new Product(
                    101L,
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
                    product.getUpdatedAt(),
                    product.getCreatedBy(),
                    product.getUpdatedBy()
            );
        });

        ProductResponse response = productService.createProduct(
                new CreateProductRequest("SKU-002", "Tea", null, "service", null, null, null)
        );

        assertThat(response.productType()).isEqualTo("SERVICE");

        ArgumentCaptor<Product> productCaptor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).create(productCaptor.capture());
        assertThat(productCaptor.getValue().getProductType()).isEqualTo("SERVICE");
        verify(auditLogWriter).write(eq(42L), eq(7L), eq("PRODUCT"), eq(101L), eq("CREATE"), eq(null), any(String.class));
    }

    @Test
    void createProductNormalizesUnrestrictedProductType() {
        CurrentUserContext.set(7L, 42L);
        when(productRepository.existsBySku("SKU-003")).thenReturn(false);
        when(productRepository.create(any(Product.class))).thenAnswer(invocation -> {
            Product product = invocation.getArgument(0);
            return new Product(
                    102L,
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
                    product.getUpdatedAt(),
                    product.getCreatedBy(),
                    product.getUpdatedBy()
            );
        });

        ProductResponse response = productService.createProduct(
                new CreateProductRequest("SKU-003", "Tea", null, " gadget ", null, null, null)
        );

        assertThat(response.productType()).isEqualTo("GADGET");
        verify(productRepository).existsBySku("SKU-003");
        verify(productRepository).create(any(Product.class));
    }

    @Test
    void mutationsRequireOrganizationContext() {
        assertThatThrownBy(() -> productService.createProduct(
                new CreateProductRequest("SKU-004", "Tea", null, "STOCK", null, null, null)
        )).isInstanceOf(MissingOrganizationContextException.class);

        verify(productRepository, never()).create(any(Product.class));
    }

    private Product product(Long id, Long organizationId, Long version) {
        return product(id, organizationId, version, true);
    }

    private Product product(Long id, Long organizationId, Long version, boolean active) {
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
                active,
                version,
                now,
                now,
                1L,
                null
        );
    }
}
