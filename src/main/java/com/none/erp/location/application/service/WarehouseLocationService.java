package com.none.erp.location.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.location.application.dto.WarehouseLocationDto;
import com.none.erp.location.domain.exception.WarehouseLocationExceptions;
import com.none.erp.location.domain.model.WarehouseLocation;
import com.none.erp.location.domain.repository.WarehouseLocationRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import com.none.erp.shared.domain.type.ActionType;
import com.none.erp.location.domain.validation.WarehouseLocationParentValidator;

@Service
public class WarehouseLocationService {


    private final WarehouseLocationRepository locationRepository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;
    private final WarehouseLocationParentValidator parentValidator;

    public WarehouseLocationService(
            WarehouseLocationRepository locationRepository,
            AuditLogWriter auditLogWriter,
            ObjectMapper objectMapper,
            WarehouseLocationParentValidator parentValidator
    ) {
        this.locationRepository = locationRepository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
        this.parentValidator = parentValidator;
    }

    @Transactional
    public WarehouseLocationDto.LocationResponse create(
            WarehouseLocationDto.CreateLocationRequest request
    ) {
        Long organizationId = requiredOrganizationId();
        ensureWarehouseExists(request.warehouseId(), organizationId);
        parentValidator.validate(request.parentId(), request.warehouseId(), organizationId);

        String code = normalizeRequired(request.code()).toUpperCase(Locale.ROOT);
        if (locationRepository.existsByCodeAndWarehouseId(code, request.warehouseId())) {
            throw new WarehouseLocationExceptions.AlreadyExists(code);
        }

        OffsetDateTime now = OffsetDateTime.now();
        WarehouseLocation location = new WarehouseLocation(
                null,
                request.warehouseId(),
                code,
                normalizeRequired(request.name()),
                request.parentId(),
                true,
                0L,
                now,
                now
        );

        WarehouseLocation saved = locationRepository.create(location);
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "WAREHOUSE_LOCATION",
                saved.getId(),
                ActionType.CREATE.name(),
                null,
                toAuditJson(saved)
        );

        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public WarehouseLocationDto.LocationResponse get(Long id) {
        Long organizationId = requiredOrganizationId();
        return locationRepository.findById(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new WarehouseLocationExceptions.NotFound(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<WarehouseLocationDto.LocationResponse> list(
            Long warehouseId,
            Long parentId,
            int page,
            int size
    ) {
        PageRequestValidator.validate(page, size);
        Long organizationId = requiredOrganizationId();
        ensureWarehouseExists(warehouseId, organizationId);

        if (parentId != null
                && !locationRepository.parentExistsInWarehouse(parentId, warehouseId, organizationId)) {
            throw new WarehouseLocationExceptions.ParentNotFound(parentId);
        }

        long totalElements = locationRepository.count(warehouseId, parentId, organizationId);
        List<WarehouseLocationDto.LocationResponse> content = locationRepository
                .findAll(warehouseId, parentId, organizationId, size, page * size)
                .stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    @Transactional
    public WarehouseLocationDto.LocationResponse update(
            Long id,
            WarehouseLocationDto.UpdateLocationRequest request
    ) {
        Long organizationId = requiredOrganizationId();
        WarehouseLocation existing = locationRepository.findById(id, organizationId)
                .orElseThrow(() -> new WarehouseLocationExceptions.NotFound(id));

        // Serialize cycle-sensitive re-parenting per organization: the advisory lock
        // is held until commit so a concurrent update cannot interleave between the
        // parent-chain walk below and the parent write.
        locationRepository.lockOrganizationForReparenting(organizationId);

        parentValidator.validate(request.parentId(), existing.getWarehouseId(), organizationId);
        ensureNoCycle(id, request.parentId(), organizationId);

        WarehouseLocation changed = new WarehouseLocation(
                existing.getId(),
                existing.getWarehouseId(),
                existing.getCode(),
                normalizeRequired(request.name()),
                request.parentId(),
                request.active(),
                existing.getVersion(),
                existing.getCreatedAt(),
                OffsetDateTime.now()
        );

        WarehouseLocation saved = locationRepository.update(
                        changed,
                        organizationId,
                        request.expectedVersion()
                )
                .orElseThrow(() -> new WarehouseLocationExceptions.VersionConflict(id));

        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "WAREHOUSE_LOCATION",
                saved.getId(),
                ActionType.UPDATE.name(),
                toAuditJson(existing),
                toAuditJson(saved)
        );

        return mapToResponse(saved);
    }

    @Transactional
    public WarehouseLocationDto.LocationResponse changeStatus(
            Long id,
            boolean active,
            WarehouseLocationDto.StatusChangeRequest request
    ) {
        Long organizationId = requiredOrganizationId();
        WarehouseLocation existing = locationRepository.findById(id, organizationId)
                .orElseThrow(() -> new WarehouseLocationExceptions.NotFound(id));

        WarehouseLocation changed = new WarehouseLocation(
                existing.getId(),
                existing.getWarehouseId(),
                existing.getCode(),
                existing.getName(),
                existing.getParentId(),
                active,
                existing.getVersion(),
                existing.getCreatedAt(),
                OffsetDateTime.now()
        );

        WarehouseLocation saved = locationRepository.update(
                        changed,
                        organizationId,
                        request.expectedVersion()
                )
                .orElseThrow(() -> new WarehouseLocationExceptions.VersionConflict(id));

        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "WAREHOUSE_LOCATION",
                saved.getId(),
                active ? ActionType.ACTIVATE.name() : ActionType.DEACTIVATE.name(),
                toAuditJson(existing),
                toAuditJson(saved)
        );

        return mapToResponse(saved);
    }

    private void ensureWarehouseExists(Long warehouseId, Long organizationId) {
        if (!locationRepository.warehouseExists(warehouseId, organizationId)) {
            throw new WarehouseLocationExceptions.WarehouseNotFound(warehouseId);
        }
    }

    private void ensureNoCycle(Long locationId, Long parentId, Long organizationId) {
        Set<Long> visited = new HashSet<>();
        Long currentId = parentId;

        while (currentId != null) {
            if (!visited.add(currentId) || currentId.equals(locationId)) {
                throw new WarehouseLocationExceptions.Cycle(locationId);
            }

            currentId = locationRepository.findById(currentId, organizationId)
                    .map(WarehouseLocation::getParentId)
                    .orElse(null);
        }
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String normalizeRequired(String value) {
        return value.trim();
    }

    private String toAuditJson(WarehouseLocation location) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", location.getId());
        snapshot.put("warehouseId", location.getWarehouseId());
        snapshot.put("code", location.getCode());
        snapshot.put("name", location.getName());
        snapshot.put("parentId", location.getParentId());
        snapshot.put("active", location.isActive());
        snapshot.put("version", location.getVersion());

        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize warehouse location audit snapshot", exception);
        }
    }

    private WarehouseLocationDto.LocationResponse mapToResponse(WarehouseLocation location) {
        return new WarehouseLocationDto.LocationResponse(
                location.getId(),
                location.getWarehouseId(),
                location.getCode(),
                location.getName(),
                location.getParentId(),
                location.isActive(),
                location.getVersion(),
                location.getCreatedAt(),
                location.getUpdatedAt()
        );
    }

}
