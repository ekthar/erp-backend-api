package com.none.erp.supplier.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.domain.type.ActionType;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import com.none.erp.supplier.application.dto.SupplierDto;
import com.none.erp.supplier.domain.exception.SupplierExceptions;
import com.none.erp.supplier.domain.model.Supplier;
import com.none.erp.supplier.domain.repository.SupplierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class SupplierService {

    private final SupplierRepository repository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public SupplierService(SupplierRepository repository,
                           AuditLogWriter auditLogWriter,
                           ObjectMapper objectMapper) {
        this.repository = repository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public SupplierDto.SupplierResponse create(SupplierDto.CreateSupplierRequest request) {
        Long organizationId = requiredOrganizationId();
        String code = normalize(request.code());
        if (repository.codeExists(organizationId, code, null)) {
            throw new SupplierExceptions.AlreadyExists("Supplier code already exists: " + code);
        }
        OffsetDateTime now = OffsetDateTime.now();
        Supplier supplier = new Supplier(
                null,
                organizationId,
                code,
                text(request.legalName()),
                text(request.displayName()),
                nullable(request.taxNumber()),
                nullable(request.phone()),
                nullable(request.email()),
                nullable(request.supplierCode()),
                request.paymentTermsDays(),
                money(request.creditLimit()),
                supplierType(request.supplierType()),
                Boolean.TRUE.equals(request.billWiseEnabled()),
                nullable(request.routeCode()),
                true,
                0L,
                now,
                now,
                currentUserId(),
                currentUserId());
        Supplier saved = repository.create(supplier);
        auditLogWriter.write(organizationId, currentUserId(), "SUPPLIER", saved.getId(),
                ActionType.CREATE.name(), null, audit(saved));
        return response(saved);
    }

    @Transactional(readOnly = true)
    public SupplierDto.SupplierResponse get(Long id) {
        return response(repository.findById(effectiveOrganizationId(), id)
                .orElseThrow(() -> new SupplierExceptions.NotFound("Supplier", id)));
    }

    @Transactional(readOnly = true)
    public PageResponse<SupplierDto.SupplierResponse> list(String search, Boolean active, int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();
        List<SupplierDto.SupplierResponse> content = repository
                .findAll(organizationId, search, active, size, page * size).stream()
                .map(this::response)
                .toList();
        return PageResponse.of(content, page, size, repository.count(organizationId, search, active));
    }

    @Transactional
    public SupplierDto.SupplierResponse update(Long id, SupplierDto.UpdateSupplierRequest request) {
        Long organizationId = requiredOrganizationId();
        Supplier existing = load(id);
        Supplier changed = new Supplier(
                id,
                organizationId,
                existing.getCode(),
                text(request.legalName()),
                text(request.displayName()),
                nullable(request.taxNumber()),
                nullable(request.phone()),
                nullable(request.email()),
                nullable(request.supplierCode()),
                request.paymentTermsDays(),
                money(request.creditLimit()),
                supplierType(request.supplierType()),
                Boolean.TRUE.equals(request.billWiseEnabled()),
                nullable(request.routeCode()),
                request.active(),
                existing.getVersion(),
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                existing.getCreatedBy(),
                currentUserId());
        Supplier saved = repository.update(changed, request.expectedVersion())
                .orElseThrow(() -> new SupplierExceptions.VersionConflict(id));
        auditLogWriter.write(organizationId, currentUserId(), "SUPPLIER", id,
                ActionType.UPDATE.name(), audit(existing), audit(saved));
        return response(saved);
    }

    @Transactional
    public SupplierDto.SupplierResponse changeStatus(
            Long id, boolean active, SupplierDto.StatusChangeRequest request) {
        Long organizationId = requiredOrganizationId();
        Supplier existing = load(id);
        Supplier saved = repository.updateStatus(organizationId, id, active, request.expectedVersion())
                .orElseThrow(() -> new SupplierExceptions.VersionConflict(id));
        auditLogWriter.write(organizationId, currentUserId(), "SUPPLIER", id,
                active ? ActionType.ACTIVATE.name() : ActionType.DEACTIVATE.name(),
                audit(existing), audit(saved));
        return response(saved);
    }

    private Supplier load(Long id) {
        return repository.findById(requiredOrganizationId(), id)
                .orElseThrow(() -> new SupplierExceptions.NotFound("Supplier", id));
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String audit(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize supplier audit snapshot", e);
        }
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private String text(String value) {
        return value.trim();
    }

    private String nullable(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String normalize(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    /** Supplier type defaults to B2B when omitted; values are uppercased (B2B/B2C). */
    private String supplierType(String value) {
        return value == null || value.isBlank() ? "B2B" : value.trim().toUpperCase(Locale.ROOT);
    }

    private BigDecimal money(BigDecimal value) {
        try {
            return value.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new SupplierExceptions.Conflict("Money values must have at most two decimal places");
        }
    }

    private SupplierDto.SupplierResponse response(Supplier supplier) {
        return new SupplierDto.SupplierResponse(
                supplier.getId(),
                supplier.getOrganizationId(),
                supplier.getCode(),
                supplier.getLegalName(),
                supplier.getDisplayName(),
                supplier.getTaxNumber(),
                supplier.getPhone(),
                supplier.getEmail(),
                supplier.getSupplierCode(),
                supplier.getPaymentTermsDays(),
                supplier.getCreditLimit(),
                supplier.getSupplierType(),
                supplier.isBillWiseEnabled(),
                supplier.getRouteCode(),
                supplier.isActive(),
                supplier.getVersion(),
                supplier.getCreatedAt(),
                supplier.getUpdatedAt());
    }
}
