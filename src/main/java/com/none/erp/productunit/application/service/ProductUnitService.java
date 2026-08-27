package com.none.erp.productunit.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.product.contract.ProductContract;
import com.none.erp.productunit.application.dto.ProductUnitDto;
import com.none.erp.productunit.domain.exception.ProductUnitExceptions;
import com.none.erp.productunit.domain.model.ProductUnit;
import com.none.erp.productunit.domain.repository.ProductUnitRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.unit.contract.UnitContract;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class ProductUnitService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String ENTITY_TYPE = "PRODUCT_UNIT";
    private static final BigDecimal BASE_CONVERSION_FACTOR = new BigDecimal("1.000000");

    private final ProductUnitRepository productUnitRepository;
    private final ProductContract productContract;
    private final UnitContract unitContract;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public ProductUnitService(
            ProductUnitRepository productUnitRepository,
            ProductContract productContract,
            UnitContract unitContract,
            AuditLogWriter auditLogWriter,
            ObjectMapper objectMapper
    ) {
        this.productUnitRepository = productUnitRepository;
        this.productContract = productContract;
        this.unitContract = unitContract;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ProductUnitDto.ProductUnitResponse create(ProductUnitDto.CreateProductUnitRequest request) {
        Long organizationId = requiredOrganizationId();

        if (!productContract.existsInOrganization(organizationId, request.productId())) {
            throw new ProductUnitExceptions.ProductNotFound(request.productId());
        }
        if (!unitContract.existsInOrganization(organizationId, request.unitId())) {
            throw new ProductUnitExceptions.UnitNotFound(request.unitId());
        }
        if (productUnitRepository.existsByProductAndUnit(request.productId(), request.unitId(), organizationId)) {
            throw new ProductUnitExceptions.AlreadyExists(request.productId(), request.unitId());
        }

        boolean base = Boolean.TRUE.equals(request.base());
        boolean barcodeRequired = Boolean.TRUE.equals(request.barcodeRequired());

        if (base) {
            enforceBaseConversionFactor(request.conversionFactor());
            Optional<ProductUnit> existingBase = productUnitRepository.findBaseByProductId(request.productId(), organizationId);
            if (existingBase.isPresent()) {
                throw new ProductUnitExceptions.BaseUnitConflict(
                        "Product " + request.productId() + " already has a base unit");
            }
        }

        OffsetDateTime now = OffsetDateTime.now();
        ProductUnit productUnit = new ProductUnit(
                null,
                organizationId,
                request.productId(),
                request.unitId(),
                request.conversionFactor(),
                base,
                barcodeRequired,
                0L,
                now,
                now,
                currentUserId(),
                currentUserId()
        );

        ProductUnit saved = productUnitRepository.create(productUnit);
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                ENTITY_TYPE,
                saved.getId(),
                "CREATE",
                null,
                toAuditJson(saved)
        );

        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public ProductUnitDto.ProductUnitResponse get(Long id) {
        Long organizationId = effectiveOrganizationId();
        ProductUnit productUnit = loadVisible(id, organizationId);
        return mapToResponse(productUnit);
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductUnitDto.ProductUnitResponse> list(Long productId, int page, int size) {
        validatePage(page, size);
        Long organizationId = effectiveOrganizationId();

        if (!productContract.existsInOrganization(organizationId, productId)) {
            throw new ProductUnitExceptions.ProductNotFound(productId);
        }

        long totalElements = productUnitRepository.countByProductId(productId, organizationId);
        List<ProductUnitDto.ProductUnitResponse> content = productUnitRepository
                .findByProductId(productId, organizationId, size, page * size)
                .stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    @Transactional
    public ProductUnitDto.ProductUnitResponse update(
            Long id,
            ProductUnitDto.UpdateProductUnitRequest request
    ) {
        Long organizationId = effectiveOrganizationId();
        ProductUnit existing = loadVisible(id, organizationId);

        boolean base = Boolean.TRUE.equals(request.base());
        boolean barcodeRequired = Boolean.TRUE.equals(request.barcodeRequired());

        if (base) {
            enforceBaseConversionFactor(request.conversionFactor());
            Optional<ProductUnit> existingBase = productUnitRepository.findBaseByProductId(existing.getProductId(), organizationId);
            if (existingBase.isPresent() && !existingBase.get().getId().equals(existing.getId())) {
                throw new ProductUnitExceptions.BaseUnitConflict(
                        "Product " + existing.getProductId() + " already has a base unit");
            }
        }

        ProductUnit changed = new ProductUnit(
                existing.getId(),
                existing.getOrganizationId(),
                existing.getProductId(),
                existing.getUnitId(),
                request.conversionFactor(),
                base,
                barcodeRequired,
                existing.getVersion(),
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                existing.getCreatedBy(),
                currentUserId()
        );

        ProductUnit saved = productUnitRepository.update(changed, organizationId, request.expectedVersion())
                .orElseThrow(() -> new ProductUnitExceptions.VersionConflict(id));

        auditLogWriter.write(
                auditOrganizationId(existing, organizationId),
                currentUserId(),
                ENTITY_TYPE,
                saved.getId(),
                "UPDATE",
                toAuditJson(existing),
                toAuditJson(saved)
        );

        return mapToResponse(saved);
    }

    private ProductUnit loadVisible(Long id, Long organizationId) {
        ProductUnit productUnit = productUnitRepository.findByIdRaw(id, organizationId)
                .orElseThrow(() -> new ProductUnitExceptions.NotFound(id));

        if (!productContract.existsInOrganization(organizationId, productUnit.getProductId())) {
            throw new ProductUnitExceptions.NotFound(id);
        }

        return productUnit;
    }

    private void enforceBaseConversionFactor(BigDecimal conversionFactor) {
        if (conversionFactor == null || conversionFactor.compareTo(BASE_CONVERSION_FACTOR) != 0) {
            throw new ProductUnitExceptions.BaseUnitConflict(
                    "Base unit conversion factor must equal 1.000000");
        }
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private Long auditOrganizationId(ProductUnit existing, Long effectiveOrganizationId) {
        return effectiveOrganizationId != null ? effectiveOrganizationId : existing.getOrganizationId();
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String toAuditJson(ProductUnit productUnit) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", productUnit.getId());
        snapshot.put("productId", productUnit.getProductId());
        snapshot.put("unitId", productUnit.getUnitId());
        snapshot.put("conversionFactor", productUnit.getConversionFactor());
        snapshot.put("base", productUnit.isBase());
        snapshot.put("barcodeRequired", productUnit.isBarcodeRequired());
        snapshot.put("version", productUnit.getVersion());

        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize product unit snapshot", exception);
        }
    }

    private ProductUnitDto.ProductUnitResponse mapToResponse(ProductUnit productUnit) {
        return new ProductUnitDto.ProductUnitResponse(
                productUnit.getId(),
                productUnit.getOrganizationId(),
                productUnit.getProductId(),
                productUnit.getUnitId(),
                productUnit.getConversionFactor(),
                productUnit.isBase(),
                productUnit.isBarcodeRequired(),
                productUnit.getVersion(),
                productUnit.getCreatedAt(),
                productUnit.getUpdatedAt()
        );
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page must be greater than or equal to zero");
        }
        if (size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }
}
