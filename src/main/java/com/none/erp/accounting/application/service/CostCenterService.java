package com.none.erp.accounting.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.accounting.application.dto.CostCenterDto;
import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.CostCenter;
import com.none.erp.accounting.domain.repository.CostCenterRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import com.none.erp.shared.domain.type.ActionType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Cost-center master CRUD and the ledger-wise cost-center report. Persistence goes
 * through the {@link CostCenterRepository} port, keeping the service Mockito-testable;
 * permissions reuse the chart-of-accounts authorities (accounting:manage/accounting:read).
 */
@Service
public class CostCenterService {

    private static final String ENTITY = "COST_CENTER";

    private final CostCenterRepository repository;
    private final AuditLogWriter audit;
    private final ObjectMapper objectMapper;

    public CostCenterService(CostCenterRepository repository, AuditLogWriter audit, ObjectMapper objectMapper) {
        this.repository = repository;
        this.audit = audit;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public CostCenterDto.CostCenterResponse create(CostCenterDto.CreateCostCenterRequest request) {
        Long org = organizationId();
        String code = normalized(request.code());
        if (repository.existsCostCenterCode(code, org)) {
            throw new AccountingExceptions.AlreadyExists(code);
        }
        validateParent(request.parentId(), org, null);
        OffsetDateTime now = OffsetDateTime.now();
        CostCenter saved = repository.createCostCenter(new CostCenter(null, org, request.parentId(), code,
                request.name().trim(), true, 0L, now, now, userId(), userId()));
        audit.write(org, userId(), ENTITY, saved.getId(), ActionType.CREATE.name(), null, json(saved));
        return response(saved);
    }

    @Transactional
    public CostCenterDto.CostCenterResponse update(Long id, CostCenterDto.UpdateCostCenterRequest request) {
        Long org = organizationId();
        CostCenter existing = repository.findCostCenter(id, org)
                .orElseThrow(() -> new AccountingExceptions.NotFound("Cost center", id));
        validateParent(request.parentId(), org, id);
        String before = json(existing);
        existing.setName(request.name().trim());
        existing.setParentId(request.parentId());
        existing.setActive(request.active());
        existing.setUpdatedAt(OffsetDateTime.now());
        existing.setUpdatedBy(userId());
        CostCenter saved = repository.updateCostCenter(existing, request.expectedVersion())
                .orElseThrow(() -> new AccountingExceptions.VersionConflict("Cost center", id));
        audit.write(org, userId(), ENTITY, id, ActionType.UPDATE.name(), before, json(saved));
        return response(saved);
    }

    @Transactional(readOnly = true)
    public CostCenterDto.CostCenterResponse get(Long id) {
        return response(repository.findCostCenter(id, effectiveOrganizationId())
                .orElseThrow(() -> new AccountingExceptions.NotFound("Cost center", id)));
    }

    @Transactional(readOnly = true)
    public PageResponse<CostCenterDto.CostCenterResponse> list(int page, int size) {
        PageRequestValidator.validate(page, size);
        Long org = effectiveOrganizationId();
        long total = repository.countCostCenters(org);
        List<CostCenterDto.CostCenterResponse> content = repository
                .listCostCenters(org, size, page * size).stream().map(this::response).toList();
        return PageResponse.of(content, page, size, total);
    }

    @Transactional
    public void delete(Long id) {
        Long org = organizationId();
        CostCenter existing = repository.findCostCenter(id, org)
                .orElseThrow(() -> new AccountingExceptions.NotFound("Cost center", id));
        if (repository.hasJournalLines(id, org)) {
            throw new AccountingExceptions.InUse("Cost center " + id + " is used by journal lines and cannot be deleted");
        }
        if (!repository.deleteCostCenter(id, org)) {
            throw new AccountingExceptions.VersionConflict("Cost center", id);
        }
        audit.write(org, userId(), ENTITY, id, ActionType.DELETE.name(), json(existing), null);
    }

    @Transactional(readOnly = true)
    public CostCenterDto.CostCenterReportResponse report(Long id, LocalDate from, LocalDate to) {
        Long org = effectiveOrganizationId();
        CostCenter center = repository.findCostCenter(id, org)
                .orElseThrow(() -> new AccountingExceptions.NotFound("Cost center", id));
        List<CostCenterDto.CostCenterReportLine> lines = repository.costCenterReport(org, id, from, to).stream()
                .map(r -> new CostCenterDto.CostCenterReportLine(r.accountId(), r.accountCode(), r.accountName(),
                        money(r.totalDebit()), money(r.totalCredit())))
                .toList();
        BigDecimal debit = lines.stream().map(CostCenterDto.CostCenterReportLine::debit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credit = lines.stream().map(CostCenterDto.CostCenterReportLine::credit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CostCenterDto.CostCenterReportResponse(id, center.getCode(), center.getName(),
                from, to, lines, debit, credit);
    }

    // --- Helpers --------------------------------------------------------------

    /** Rejects missing/self parents and parent cycles, mirroring account-group validation. */
    private void validateParent(Long parentId, Long org, Long id) {
        if (parentId == null) {
            return;
        }
        if (id != null && id.equals(parentId)) {
            throw new AccountingExceptions.SelfParent();
        }
        if (!repository.existsCostCenterId(parentId, org)) {
            throw new AccountingExceptions.InvalidParent(parentId);
        }
        Long cursor = parentId;
        Set<Long> visited = new HashSet<>();
        while (cursor != null) {
            if (!visited.add(cursor)) {
                return;
            }
            CostCenter parent = repository.findCostCenter(cursor, org).orElse(null);
            if (parent == null) {
                return;
            }
            if (parent.getId().equals(id)) {
                throw new AccountingExceptions.Cycle();
            }
            cursor = parent.getParentId();
        }
    }

    private Long organizationId() {
        return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private Long userId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String normalized(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private CostCenterDto.CostCenterResponse response(CostCenter c) {
        return new CostCenterDto.CostCenterResponse(c.getId(), c.getOrganizationId(), c.getParentId(),
                c.getCode(), c.getName(), c.isActive(), c.getVersion(), c.getCreatedAt(), c.getUpdatedAt());
    }

    private String json(CostCenter c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("organizationId", c.getOrganizationId());
        m.put("parentId", c.getParentId());
        m.put("code", c.getCode());
        m.put("name", c.getName());
        m.put("active", c.isActive());
        m.put("version", c.getVersion());
        try {
            return objectMapper.writeValueAsString(m);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize cost-center audit snapshot", ex);
        }
    }
}
