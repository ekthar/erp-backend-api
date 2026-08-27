package com.none.erp.brand.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.brand.application.dto.BrandDto;
import com.none.erp.brand.domain.exception.BrandExceptions;
import com.none.erp.brand.domain.model.Brand;
import com.none.erp.brand.domain.repository.BrandRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class BrandService {

    private static final int MAX_PAGE_SIZE = 100;

    private final BrandRepository brandRepository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public BrandService(BrandRepository brandRepository,
                        AuditLogWriter auditLogWriter,
                        ObjectMapper objectMapper) {
        this.brandRepository = brandRepository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public BrandDto.BrandResponse create(BrandDto.CreateBrandRequest request) {
        Long organizationId = requiredOrganizationId();
        String name = normalizeRequired(request.name());
        if (brandRepository.existsByNameAndOrganizationId(name, organizationId)) {
            throw new BrandExceptions.AlreadyExists(name);
        }

        OffsetDateTime now = OffsetDateTime.now();
        Brand saved = brandRepository.create(new Brand(null, organizationId, name, true, 0L, now, now, currentUserId(), currentUserId()));
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "BRAND",
                saved.getId(),
                "CREATE",
                null,
                toAuditJson(saved)
        );
        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public BrandDto.BrandResponse get(Long id) {
        Long organizationId = effectiveOrganizationId();
        return brandRepository.findByIdAndOrganizationId(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new BrandExceptions.NotFound(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<BrandDto.BrandResponse> list(int page, int size, String search) {
        validatePage(page, size);
        Long organizationId = effectiveOrganizationId();
        long totalElements = brandRepository.countByOrganizationId(organizationId, search);
        List<BrandDto.BrandResponse> content = brandRepository
                .findAllByOrganizationId(organizationId, size, page * size, search)
                .stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    @Transactional
    public BrandDto.BrandResponse update(Long id, BrandDto.UpdateBrandRequest request) {
        Long organizationId = requiredOrganizationId();
        Brand existing = brandRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new BrandExceptions.NotFound(id));

        String name = normalizeRequired(request.name());
        if (!name.equals(existing.getName()) && brandRepository.existsByNameAndOrganizationId(name, organizationId)) {
            throw new BrandExceptions.AlreadyExists(name);
        }

        Brand changed = new Brand(
                existing.getId(),
                existing.getOrganizationId(),
                name,
                request.isActive(),
                existing.getVersion(),
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                existing.getCreatedBy(),
                currentUserId()
        );

        Brand saved = brandRepository.update(changed, request.expectedVersion())
                .orElseThrow(() -> new BrandExceptions.VersionConflict(id));

        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "BRAND",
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

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String normalizeRequired(String value) {
        return value.trim();
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page must be greater than or equal to zero");
        }
        if (size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }

    private BrandDto.BrandResponse mapToResponse(Brand brand) {
        return new BrandDto.BrandResponse(
                brand.getId(),
                brand.getOrganizationId(),
                brand.getName(),
                brand.isActive(),
                brand.getVersion(),
                brand.getCreatedAt(),
                brand.getUpdatedAt()
        );
    }

    private String toAuditJson(Brand brand) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", brand.getId());
        snapshot.put("organizationId", brand.getOrganizationId());
        snapshot.put("name", brand.getName());
        snapshot.put("active", brand.isActive());
        snapshot.put("version", brand.getVersion());

        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize brand audit snapshot", exception);
        }
    }
}