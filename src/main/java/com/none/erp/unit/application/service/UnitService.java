package com.none.erp.unit.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.unit.application.dto.UnitDto.CreateUnitRequest;
import com.none.erp.unit.application.dto.UnitDto.UnitResponse;
import com.none.erp.unit.application.dto.UnitDto.UpdateUnitRequest;
import com.none.erp.unit.domain.exception.UnitAlreadyExistsException;
import com.none.erp.unit.domain.exception.UnitNotFoundException;
import com.none.erp.unit.domain.exception.UnitVersionConflictException;
import com.none.erp.unit.domain.model.Unit;
import com.none.erp.unit.domain.repository.UnitRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class UnitService {

    private static final int MAX_PAGE_SIZE = 100;

    private final UnitRepository unitRepository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public UnitService(UnitRepository unitRepository,
                       AuditLogWriter auditLogWriter,
                       ObjectMapper objectMapper) {
        this.unitRepository = unitRepository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public UnitResponse createUnit(CreateUnitRequest request) {
        Long organizationId = requiredOrganizationId();
        String code = normalizeCode(request.code());

        if (unitRepository.existsByCodeAndOrganizationId(code, organizationId)) {
            throw new UnitAlreadyExistsException(code);
        }

        OffsetDateTime now = OffsetDateTime.now();
        Unit unit = new Unit(
                null,
                organizationId,
                code,
                normalizeRequired(request.name()),
                request.decimalScale(),
                0L,
                now,
                now,
                currentUserId(),
                currentUserId()
        );

        Unit saved = unitRepository.create(unit);
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "UNIT",
                saved.getId(),
                "CREATE",
                null,
                toAuditJson(saved)
        );
        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public UnitResponse getUnitById(Long id) {
        Long organizationId = effectiveOrganizationId();
        return unitRepository.findByIdAndOrganizationId(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new UnitNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<UnitResponse> getUnits(int page, int size, String search) {
        validatePage(page, size);
        Long organizationId = effectiveOrganizationId();
        int offset = page * size;
        long totalElements = unitRepository.countByOrganizationId(organizationId, search);
        List<UnitResponse> content = unitRepository
                .findAllByOrganizationId(organizationId, size, offset, search)
                .stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    @Transactional
    public UnitResponse updateUnit(Long id, UpdateUnitRequest request) {
        Long organizationId = requiredOrganizationId();
        Unit existing = unitRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new UnitNotFoundException(id));

        Unit updated = new Unit(
                existing.getId(),
                existing.getOrganizationId(),
                existing.getCode(),
                normalizeRequired(request.name()),
                request.decimalScale(),
                existing.getVersion(),
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                existing.getCreatedBy(),
                currentUserId()
        );

        Unit saved = unitRepository.update(updated, request.expectedVersion())
                .orElseThrow(() -> new UnitVersionConflictException(id));

        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "UNIT",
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

    private String normalizeCode(String value) {
        return normalizeRequired(value).toLowerCase(Locale.ROOT);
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

    private UnitResponse mapToResponse(Unit unit) {
        return new UnitResponse(
                unit.getId(),
                unit.getOrganizationId(),
                unit.getCode(),
                unit.getName(),
                unit.getDecimalScale(),
                unit.getVersion(),
                unit.getCreatedAt(),
                unit.getUpdatedAt()
        );
    }

    private String toAuditJson(Unit unit) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", unit.getId());
        snapshot.put("organizationId", unit.getOrganizationId());
        snapshot.put("code", unit.getCode());
        snapshot.put("name", unit.getName());
        snapshot.put("decimalScale", unit.getDecimalScale());
        snapshot.put("version", unit.getVersion());

        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize unit audit snapshot", exception);
        }
    }
}
