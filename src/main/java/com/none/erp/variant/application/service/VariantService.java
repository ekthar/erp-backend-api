package com.none.erp.variant.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.variant.application.dto.VariantDto;
import com.none.erp.variant.domain.exception.VariantExceptions;
import com.none.erp.variant.domain.model.Variant;
import com.none.erp.variant.domain.repository.VariantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class VariantService {

    private static final int MAX_PAGE_SIZE = 100;

    private final VariantRepository variantRepository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public VariantService(
            VariantRepository variantRepository,
            AuditLogWriter auditLogWriter,
            ObjectMapper objectMapper
    ) {
        this.variantRepository = variantRepository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public VariantDto.VariantResponse create(VariantDto.CreateVariantRequest request) {
        Long organizationId = requiredOrganizationId();

        if (!variantRepository.productExists(request.productId(), organizationId)) {
            throw new VariantExceptions.ProductNotFound(request.productId());
        }

        String variantCode = normalizeRequired(request.variantCode()).toUpperCase(Locale.ROOT);
        if (variantRepository.existsByCodeAndProductId(variantCode, request.productId())) {
            throw new VariantExceptions.AlreadyExists(variantCode);
        }

        OffsetDateTime now = OffsetDateTime.now();
        Variant variant = new Variant(
                null,
                organizationId,
                request.productId(),
                variantCode,
                normalizeRequired(request.name()),
                request.attributes(),
                true,
                0L,
                now,
                now,
                currentUserId(),
                currentUserId()
        );

        Variant saved = variantRepository.create(variant, serializeAttributes(request.attributes()));
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "PRODUCT_VARIANT",
                saved.getId(),
                "CREATE",
                null,
                toAuditJson(saved)
        );

        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public VariantDto.VariantResponse get(Long id) {
        Long organizationId = effectiveOrganizationId();
        return variantRepository.findById(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new VariantExceptions.NotFound(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<VariantDto.VariantResponse> list(Long productId, int page, int size) {
        validatePage(page, size);
        Long organizationId = effectiveOrganizationId();

        if (!variantRepository.productExists(productId, organizationId)) {
            throw new VariantExceptions.ProductNotFound(productId);
        }

        long totalElements = variantRepository.countByProductId(productId, organizationId);
        List<VariantDto.VariantResponse> content = variantRepository
                .findAllByProductId(productId, organizationId, size, page * size)
                .stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    @Transactional
    public VariantDto.VariantResponse update(
            Long id,
            VariantDto.UpdateVariantRequest request
    ) {
        Long organizationId = effectiveOrganizationId();
        Variant existing = variantRepository.findById(id, organizationId)
                .orElseThrow(() -> new VariantExceptions.NotFound(id));

        Map<String, Object> attributes = request.attributes() != null
                ? request.attributes()
                : existing.getAttributes();

        Variant changed = new Variant(
                existing.getId(),
                existing.getOrganizationId(),
                existing.getProductId(),
                existing.getVariantCode(),
                normalizeRequired(request.name()),
                attributes,
                request.isActive(),
                existing.getVersion(),
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                existing.getCreatedBy(),
                currentUserId()
        );

        Variant saved = variantRepository.update(
                        changed,
                        organizationId,
                        request.expectedVersion(),
                        serializeAttributes(attributes)
                )
                .orElseThrow(() -> new VariantExceptions.VersionConflict(id));

        auditLogWriter.write(
                auditOrganizationId(existing, organizationId),
                currentUserId(),
                "PRODUCT_VARIANT",
                saved.getId(),
                "UPDATE",
                toAuditJson(existing),
                toAuditJson(saved)
        );

        return mapToResponse(saved);
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

        private Long auditOrganizationId(Variant existing, Long effectiveOrganizationId) {
        return effectiveOrganizationId != null ? effectiveOrganizationId : existing.getOrganizationId();
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String normalizeRequired(String value) {
        return value.trim();
    }

    private String serializeAttributes(Map<String, Object> attributes) {
        if (attributes == null) {
            return null;
        }

        try {
            return objectMapper.writeValueAsString(attributes);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize variant attributes", exception);
        }
    }

    private String toAuditJson(Variant variant) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", variant.getId());
        snapshot.put("productId", variant.getProductId());
        snapshot.put("variantCode", variant.getVariantCode());
        snapshot.put("name", variant.getName());
        snapshot.put("attributes", variant.getAttributes());
        snapshot.put("active", variant.isActive());
        snapshot.put("version", variant.getVersion());

        return serializeAttributes(snapshot);
    }

    private VariantDto.VariantResponse mapToResponse(Variant variant) {
        return new VariantDto.VariantResponse(
                variant.getId(),
                variant.getOrganizationId(),
                variant.getProductId(),
                variant.getVariantCode(),
                variant.getName(),
                variant.getAttributes(),
                variant.isActive(),
                variant.getVersion(),
                variant.getCreatedAt(),
                variant.getUpdatedAt()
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
