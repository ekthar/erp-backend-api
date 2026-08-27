package com.none.erp.warehouse.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.warehouse.application.dto.WarehouseDto;
import com.none.erp.warehouse.domain.exception.WarehouseExceptions;
import com.none.erp.warehouse.domain.model.Warehouse;
import com.none.erp.warehouse.domain.repository.WarehouseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class WarehouseService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String DEFAULT_WAREHOUSE_TYPE = "STANDARD";

    private final WarehouseRepository warehouseRepository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public WarehouseService(
            WarehouseRepository warehouseRepository,
            AuditLogWriter auditLogWriter,
            ObjectMapper objectMapper
    ) {
        this.warehouseRepository = warehouseRepository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public WarehouseDto.WarehouseResponse create(WarehouseDto.CreateWarehouseRequest request) {
        Long organizationId = requiredOrganizationId();

        if (!warehouseRepository.storeExists(request.storeId(), organizationId)) {
            throw new WarehouseExceptions.StoreNotFound(request.storeId());
        }

        String code = normalizeRequired(request.code()).toUpperCase(Locale.ROOT);
        if (warehouseRepository.existsByCodeAndStoreId(code, request.storeId())) {
            throw new WarehouseExceptions.AlreadyExists(code);
        }

        OffsetDateTime now = OffsetDateTime.now();
        Warehouse warehouse = new Warehouse(
                null,
                request.storeId(),
                code,
                normalizeRequired(request.name()),
                normalizeOptional(request.warehouseType(), DEFAULT_WAREHOUSE_TYPE),
                request.stockWarehouse() == null || request.stockWarehouse(),
                request.allowNegativeStock() != null && request.allowNegativeStock(),
                true,
                0L,
                now,
                now,
                currentUserId(),
                currentUserId()
        );

        Warehouse saved = warehouseRepository.create(warehouse);
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "WAREHOUSE",
                saved.getId(),
                "CREATE",
                null,
                toAuditJson(saved)
        );

        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public WarehouseDto.WarehouseResponse get(Long id) {
        Long organizationId = effectiveOrganizationId();
        return warehouseRepository.findById(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new WarehouseExceptions.NotFound(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<WarehouseDto.WarehouseResponse> list(Long storeId, int page, int size) {
        validatePage(page, size);
        Long organizationId = effectiveOrganizationId();

        if (storeId != null && !warehouseRepository.storeExists(storeId, organizationId)) {
            throw new WarehouseExceptions.StoreNotFound(storeId);
        }

        long totalElements = warehouseRepository.count(organizationId, storeId);
        List<WarehouseDto.WarehouseResponse> content = warehouseRepository
                .findAll(organizationId, storeId, size, page * size)
                .stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    @Transactional
    public WarehouseDto.WarehouseResponse update(
            Long id,
            WarehouseDto.UpdateWarehouseRequest request
    ) {
        Long organizationId = requiredOrganizationId();
        Warehouse existing = warehouseRepository.findById(id, organizationId)
                .orElseThrow(() -> new WarehouseExceptions.NotFound(id));

        String warehouseType = request.warehouseType() == null
                ? existing.getWarehouseType()
                : normalizeRequired(request.warehouseType()).toUpperCase(Locale.ROOT);

        Warehouse changed = new Warehouse(
                existing.getId(),
                existing.getStoreId(),
                existing.getCode(),
                normalizeRequired(request.name()),
                warehouseType,
                request.stockWarehouse(),
                request.allowNegativeStock(),
                request.active(),
                existing.getVersion(),
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                existing.getCreatedBy(),
                currentUserId()
        );

        Warehouse saved = warehouseRepository.update(
                        changed,
                        organizationId,
                        request.expectedVersion()
                )
                .orElseThrow(() -> new WarehouseExceptions.VersionConflict(id));

        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "WAREHOUSE",
                saved.getId(),
                "UPDATE",
                toAuditJson(existing),
                toAuditJson(saved)
        );

        return mapToResponse(saved);
    }

    @Transactional
    public WarehouseDto.WarehouseResponse changeStatus(
            Long id,
            boolean active,
            WarehouseDto.StatusChangeRequest request
    ) {
        Long organizationId = requiredOrganizationId();
        Warehouse existing = warehouseRepository.findById(id, organizationId)
                .orElseThrow(() -> new WarehouseExceptions.NotFound(id));

        Warehouse changed = new Warehouse(
                existing.getId(),
                existing.getStoreId(),
                existing.getCode(),
                existing.getName(),
                existing.getWarehouseType(),
                existing.isStockWarehouse(),
                existing.allowsNegativeStock(),
                active,
                existing.getVersion(),
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                existing.getCreatedBy(),
                currentUserId()
        );

        Warehouse saved = warehouseRepository.update(changed, organizationId, request.expectedVersion())
                .orElseThrow(() -> new WarehouseExceptions.VersionConflict(id));

        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "WAREHOUSE",
                saved.getId(),
                active ? "ACTIVATE" : "DEACTIVATE",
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

    private String normalizeOptional(String value, String defaultValue) {
        return value == null || value.isBlank()
                ? defaultValue
                : value.trim().toUpperCase(Locale.ROOT);
    }

    private String toAuditJson(Warehouse warehouse) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", warehouse.getId());
        snapshot.put("storeId", warehouse.getStoreId());
        snapshot.put("code", warehouse.getCode());
        snapshot.put("name", warehouse.getName());
        snapshot.put("warehouseType", warehouse.getWarehouseType());
        snapshot.put("stockWarehouse", warehouse.isStockWarehouse());
        snapshot.put("allowNegativeStock", warehouse.allowsNegativeStock());
        snapshot.put("active", warehouse.isActive());
        snapshot.put("version", warehouse.getVersion());
        return serializeAuditSnapshot(snapshot);
    }

    private String serializeAuditSnapshot(Map<String, Object> snapshot) {
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize warehouse audit snapshot", exception);
        }
    }

    private WarehouseDto.WarehouseResponse mapToResponse(Warehouse warehouse) {
        return new WarehouseDto.WarehouseResponse(
                warehouse.getId(),
                warehouse.getStoreId(),
                warehouse.getCode(),
                warehouse.getName(),
                warehouse.getWarehouseType(),
                warehouse.isStockWarehouse(),
                warehouse.allowsNegativeStock(),
                warehouse.isActive(),
                warehouse.getVersion(),
                warehouse.getCreatedAt(),
                warehouse.getUpdatedAt()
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
