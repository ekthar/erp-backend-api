package com.none.erp.product.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.barcode.application.dto.BarcodeDto;
import com.none.erp.product.application.dto.ProductDto.CreateProductRequest;
import com.none.erp.product.application.dto.ProductDto.ProductResponse;
import com.none.erp.barcode.application.service.BarcodeService;
import com.none.erp.brand.domain.repository.BrandRepository;
import com.none.erp.category.domain.repository.CategoryRepository;
import com.none.erp.product.application.dto.ProductDto.UpdateProductRequest;
import com.none.erp.product.domain.exception.ProductAlreadyExistsException;
import com.none.erp.product.domain.exception.ProductNotFoundException;
import com.none.erp.product.domain.exception.ProductVersionConflictException;
import com.none.erp.product.domain.model.Product;
import com.none.erp.product.domain.repository.ProductRepository;
import com.none.erp.product.event.ProductUpdatedEvent;
import com.none.erp.outbox.application.OutboxEventAppender;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.cache.ProductLookupCache;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import com.none.erp.shared.domain.type.ActionType;

@Service
public class ProductService {


    private final ProductRepository productRepository;
    private final BarcodeService barcodeService;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;
    private final OutboxEventAppender outboxEventAppender;
    private final ProductLookupCache productLookupCache;

    public ProductService(ProductRepository productRepository,
                          BarcodeService barcodeService,
                          CategoryRepository categoryRepository,
                          BrandRepository brandRepository,
                          AuditLogWriter auditLogWriter,
                          ObjectMapper objectMapper,
                          OutboxEventAppender outboxEventAppender,
                          ProductLookupCache productLookupCache) {
        this.productRepository = productRepository;
        this.barcodeService = barcodeService;
        this.categoryRepository = categoryRepository;
        this.brandRepository = brandRepository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
        this.outboxEventAppender = outboxEventAppender;
        this.productLookupCache = productLookupCache;
    }

    @Transactional
    public ProductResponse createProduct(CreateProductRequest request) {
        Long organizationId = requiredOrganizationId();
        String sku = normalize(request.sku());
        String productType = normalize(request.productType()).toUpperCase();

        // The existing schema defines SKU as globally unique. Preserve that rule
        // until the product owner explicitly changes it to organization scope.
        if (productRepository.existsBySku(sku)) {
            throw new ProductAlreadyExistsException(sku);
        }
        validateClassifications(request.categoryId(), request.brandId(), organizationId);
        OffsetDateTime now = OffsetDateTime.now();
        Product product = new Product(
                null,
                organizationId,
                sku,
                normalize(request.name()),
                normalizeNullable(request.description()),
                request.categoryId(),
                request.brandId(),
                productType,
                Boolean.TRUE.equals(request.trackBatch()),
                Boolean.TRUE.equals(request.trackSerial()),
                Boolean.TRUE.equals(request.trackExpiry()),
                true,
                0L,
                now,
                now,
                currentUserId(),
                currentUserId(),
                Boolean.TRUE.equals(request.weighInProduct()),
                request.weighInProductId(),
                request.taxCategoryId()
        );

        Product saved = productRepository.create(product);
        barcodeService.ensureAutoBarcode(saved.getId());

        if (request.manualBarcode() != null && !request.manualBarcode().isBlank()) {
            barcodeService.replaceManualBarcode(
                    saved.getId(),
                    new BarcodeDto.ManualBarcodeRequest(request.manualBarcode(), null)
            );
        }

        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "PRODUCT",
                saved.getId(),
                ActionType.CREATE.name(),
                null,
                toAuditJson(saved)
        );
        return mapToResponse(saved);
    }

    /**
     * Import-only entry point: runs the creation in its own transaction so a
     * PostgreSQL constraint failure aborts only this row, never the caller's
     * surrounding work. The independent commit is what lets a bulk import skip
     * conflicting rows instead of losing the whole batch to rollback-only.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ProductResponse createProductInNewTransaction(CreateProductRequest request) {
        return createProduct(request);
    }

    @Transactional(readOnly = true)
    public ProductResponse getProductById(Long id) {
        Long organizationId = effectiveOrganizationId();
        return productRepository.findByIdAndOrganizationId(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new ProductNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> getProducts(int page,
                                                      int size,
                                                      String search,
                                                      Boolean active) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();
        int offset = page * size;
        long totalElements = productRepository.countByOrganizationId(organizationId, search, active);
        List<ProductResponse> content = productRepository
                .findAllByOrganizationId(organizationId, size, offset, search, active)
                .stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    @Transactional
    public ProductResponse updateProduct(Long id, UpdateProductRequest request) {
        Long organizationId = effectiveOrganizationId();
        Product existing = findProduct(id, organizationId);

        validateClassifications(request.categoryId(), request.brandId(), organizationId);
        Product updated = new Product(
                existing.getId(),
                existing.getOrganizationId(),
                existing.getSku(),
                normalize(request.name()),
                normalizeNullable(request.description()),
                request.categoryId() != null ? request.categoryId() : existing.getCategoryId(),
                request.brandId() != null ? request.brandId() : existing.getBrandId(),
                normalize(request.productType()).toUpperCase(),
                request.trackBatch() != null ? request.trackBatch() : existing.isTrackBatch(),
                request.trackSerial() != null ? request.trackSerial() : existing.isTrackSerial(),
                request.trackExpiry() != null ? request.trackExpiry() : existing.isTrackExpiry(),
                request.isActive() != null ? request.isActive() : existing.isActive(),
                existing.getVersion(),
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                existing.getCreatedBy(),
                currentUserId(),
                request.weighInProduct() != null ? request.weighInProduct() : existing.isWeighInProduct(),
                request.weighInProductId() != null ? request.weighInProductId() : existing.getWeighInProductId(),
                request.taxCategoryId() != null ? request.taxCategoryId() : existing.getTaxCategoryId()
        );

        Product saved = productRepository.update(updated, request.expectedVersion())
                .orElseThrow(() -> new ProductVersionConflictException(id));

        auditLogWriter.write(
                auditOrganizationId(existing, organizationId),
                currentUserId(),
                "PRODUCT",
                saved.getId(),
                ActionType.UPDATE.name(),
                toAuditJson(existing),
                toAuditJson(saved)
        );

        outboxEventAppender.append(new ProductUpdatedEvent(
                saved.getOrganizationId(), saved.getId(), saved.getSku(), saved.getName(), saved.getDescription(),
                saved.getCategoryId(), saved.getBrandId(), saved.getProductType(), saved.isTrackBatch(),
                saved.isTrackSerial(), saved.isTrackExpiry(), saved.isActive(), saved.getVersion(),
                saved.getUpdatedAt()));

        // Product payloads surface in the POS barcode lookup: invalidate the org-scoped
        // read-through cache (version-key bump; fail-open on Redis errors).
        productLookupCache.bumpVersion(saved.getOrganizationId());
        return mapToResponse(saved);
    }

    @Transactional
    public ProductResponse changeStatus(Long id, boolean active, Long expectedVersion) {
        Long organizationId = effectiveOrganizationId();
        Product existing = findProduct(id, organizationId);

        Product updated = new Product(
                existing.getId(),
                existing.getOrganizationId(),
                existing.getSku(),
                existing.getName(),
                existing.getDescription(),
                existing.getCategoryId(),
                existing.getBrandId(),
                existing.getProductType(),
                existing.isTrackBatch(),
                existing.isTrackSerial(),
                existing.isTrackExpiry(),
                active,
                existing.getVersion(),
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                existing.getCreatedBy(),
                currentUserId(),
                existing.isWeighInProduct(),
                existing.getWeighInProductId(),
                existing.getTaxCategoryId()
        );

        Product saved = productRepository.update(updated, expectedVersion)
                .orElseThrow(() -> new ProductVersionConflictException(id));

        auditLogWriter.write(
                auditOrganizationId(existing, organizationId),
                currentUserId(),
                "PRODUCT",
                saved.getId(),
                active ? ActionType.ACTIVATE.name() : ActionType.DEACTIVATE.name(),
                toAuditJson(existing),
                toAuditJson(saved)
        );

        // Deactivation hides the product from POS: invalidate the org-scoped read-through
        // lookup cache (version-key bump; fail-open on Redis errors).
        productLookupCache.bumpVersion(saved.getOrganizationId());
        return mapToResponse(saved);
    }

    private void validateClassifications(Long categoryId, Long brandId, Long organizationId) {
        if (categoryId != null) {
            var category = categoryRepository.findByIdAndOrganizationId(categoryId, organizationId)
                    .orElseThrow(() -> new IllegalArgumentException("Category does not exist in the current organization: " + categoryId));
            if (!category.isActive()) {
                throw new IllegalArgumentException("Category is inactive: " + categoryId);
            }
        }
        if (brandId != null) {
            var brand = brandRepository.findByIdAndOrganizationId(brandId, organizationId)
                    .orElseThrow(() -> new IllegalArgumentException("Brand does not exist in the current organization: " + brandId));
            if (!brand.isActive()) {
                throw new IllegalArgumentException("Brand is inactive: " + brandId);
            }
        }
    }

    private Product findProduct(Long id, Long organizationId) {
        return productRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new ProductNotFoundException(id));
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private Long auditOrganizationId(Product existing, Long effectiveOrganizationId) {
        return effectiveOrganizationId != null ? effectiveOrganizationId : existing.getOrganizationId();
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }


    private String normalize(String value) {
        return value.trim();
    }

    private String normalizeNullable(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private ProductResponse mapToResponse(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getOrganizationId(),
                product.getSku(),
                product.getName(),
                product.getDescription(),
                product.getCategoryId(),
                product.getBrandId(),
                product.getProductType(),
                product.isTrackBatch(),
                product.isTrackSerial(),
                product.isTrackExpiry(),
                product.isActive(),
                product.getVersion(),
                product.getCreatedAt(),
                product.getUpdatedAt(),
                product.isWeighInProduct(),
                product.getWeighInProductId(),
                product.getTaxCategoryId()
        );
    }

    private String toAuditJson(Product product) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", product.getId());
        snapshot.put("organizationId", product.getOrganizationId());
        snapshot.put("sku", product.getSku());
        snapshot.put("name", product.getName());
        snapshot.put("description", product.getDescription());
        snapshot.put("categoryId", product.getCategoryId());
        snapshot.put("brandId", product.getBrandId());
        snapshot.put("productType", product.getProductType());
        snapshot.put("trackBatch", product.isTrackBatch());
        snapshot.put("trackSerial", product.isTrackSerial());
        snapshot.put("trackExpiry", product.isTrackExpiry());
        snapshot.put("isActive", product.isActive());
        snapshot.put("version", product.getVersion());

        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize product audit snapshot", exception);
        }
    }
}
