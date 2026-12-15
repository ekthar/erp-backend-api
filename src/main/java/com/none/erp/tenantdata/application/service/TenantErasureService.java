package com.none.erp.tenantdata.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.tenantdata.infrastructure.persistence.jooq.JooqTenantDataRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * DPDP erasure for a tenant: deactivates the organization, redacts customer/supplier PII,
 * deactivates and renames users, and marks the erasure — all in one transaction. Financial
 * rows (sales, payments, journal entries, ...) are retained for statutory retention; the
 * erasure summary records that fact explicitly.
 *
 * <p>Super-admin-only: enforced here (403 via {@link AccessDeniedException}) in addition to
 * the {@code tenantdata:manage} authority on the endpoint, because erasure is destructive
 * beyond the tenant's own administrators.</p>
 */
@Service
public class TenantErasureService {

    private static final Logger log = LoggerFactory.getLogger(TenantErasureService.class);

    private final JooqTenantDataRepository repository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public TenantErasureService(JooqTenantDataRepository repository,
                                AuditLogWriter auditLogWriter,
                                ObjectMapper objectMapper) {
        this.repository = repository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ErasureReceipt erase(ErasureRequest request) {
        if (request == null || request.organizationId() == null) {
            throw new IllegalArgumentException("Target organization ID must be provided for erasure");
        }
        if (!CurrentUserContext.isSuperAdmin()) {
            throw new AccessDeniedException("Tenant data erasure is restricted to super administrators");
        }
        Long organizationId = request.organizationId();
        Long requestedBy = CurrentUserContext.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("Authenticated user context is required"));

        JooqTenantDataRepository.ErasureCounts counts = repository.eraseTenantPii(organizationId);
        OffsetDateTime completedAt = OffsetDateTime.now();
        String summaryJson = toJson(summary(organizationId, requestedBy, completedAt, counts));
        repository.insertErasureLog(organizationId, requestedBy, completedAt, summaryJson);
        auditLogWriter.write(organizationId, requestedBy, "ORGANIZATION", organizationId, "ERASE", null, summaryJson);
        log.info("DPDP erasure completed for organization {} by user {}: {}", organizationId, requestedBy, counts);

        return new ErasureReceipt(organizationId, requestedBy, completedAt,
                counts.partiesRedacted(), counts.addressesCleared(), counts.usersDeactivated());
    }

    private Map<String, Object> summary(Long organizationId, Long requestedBy,
                                        OffsetDateTime completedAt,
                                        JooqTenantDataRepository.ErasureCounts counts) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("organizationId", organizationId);
        summary.put("requestedBy", requestedBy);
        summary.put("completedAt", completedAt.toString());
        summary.put("partiesRedacted", counts.partiesRedacted());
        summary.put("addressesCleared", counts.addressesCleared());
        summary.put("usersDeactivated", counts.usersDeactivated());
        summary.put("organizationDeactivated", true);
        // DPDP legal basis: financial records are retained by law even after erasure of PII.
        summary.put("financialRowsRetained", true);
        return summary;
    }

    private String toJson(Map<String, Object> summary) {
        try {
            return objectMapper.writeValueAsString(summary);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize erasure summary", e);
        }
    }

    public record ErasureRequest(Long organizationId) {
    }

    public record ErasureReceipt(Long organizationId, Long requestedBy, OffsetDateTime completedAt,
                                 int partiesRedacted, int addressesCleared, int usersDeactivated) {
    }
}
