package com.none.erp.organization.businessunit.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.organization.businessunit.application.dto.BusinessUnitDto.*;
import com.none.erp.organization.businessunit.domain.exception.BusinessUnitExceptions;
import com.none.erp.organization.businessunit.domain.model.BusinessUnit;
import com.none.erp.organization.businessunit.domain.repository.BusinessUnitRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.domain.type.ActionType;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Business unit application service: CRUD with optimistic versions, activate/
 * deactivate, delete guards, and the one-level nested tree. Guards:
 * <ul>
 *   <li>deactivate a unit that still has ACTIVE stores -> 409 (deactivated stores
 *       may stay attached — history stays intact);</li>
 *   <li>delete a unit ever referenced by any store or having child units -> 409;</li>
 *   <li>parent assignment: parent must exist in the same organization, be a ROOT
 *       unit (one nesting level) and must not create a cycle — which the one-level
 *       rule makes impossible by construction (a unit with children cannot gain a
 *       parent either).</li>
 * </ul>
 */
@Service
public class BusinessUnitService {

    private static final String ENTITY_TYPE = "BUSINESS_UNIT";

    private final BusinessUnitRepository businessUnitRepository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public BusinessUnitService(BusinessUnitRepository businessUnitRepository,
                               AuditLogWriter auditLogWriter,
                               ObjectMapper objectMapper) {
        this.businessUnitRepository = businessUnitRepository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public BusinessUnitResponse createBusinessUnit(Long targetOrganizationId, CreateBusinessUnitRequest request) {
        Long organizationId = CurrentUserContext.resolveWriteOrganizationId(targetOrganizationId);
        String upperCode = request.code().toUpperCase();
        if (businessUnitRepository.existsByCodeAndOrganizationId(upperCode, organizationId)) {
            throw new BusinessUnitExceptions.InvalidState(
                    "Business unit code already exists for this organization: " + upperCode);
        }
        validateParent(request.parentId(), organizationId, null);

        Long actorId = CurrentUserContext.getCurrentUserId().orElse(null);
        BusinessUnit saved = businessUnitRepository.insert(new BusinessUnit(
                null,
                organizationId,
                upperCode,
                request.name(),
                request.parentId(),
                true,
                0L,
                actorId,
                actorId,
                null,
                null
        ));

        auditLogWriter.write(organizationId, actorId, ENTITY_TYPE, saved.getId(),
                ActionType.CREATE.name(), null, toAuditJson(saved));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public BusinessUnitResponse getBusinessUnit(Long id) {
        return businessUnitRepository.findByIdAndOrganizationId(id, CurrentUserContext.getEffectiveOrganizationId())
                .map(this::toResponse)
                .orElseThrow(() -> new BusinessUnitExceptions.NotFound(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<BusinessUnitResponse> getAllBusinessUnits(String search, int page, int size) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        int offset = page * size;
        ResponseDto.PageResult<BusinessUnit> pageResult =
                businessUnitRepository.findAll(organizationId, search, size, offset);
        List<BusinessUnitResponse> content = pageResult.content().stream().map(this::toResponse).toList();
        return PageResponse.of(content, page, size, pageResult.totalElements());
    }

    @Transactional
    public BusinessUnitResponse updateBusinessUnit(Long id, UpdateBusinessUnitRequest request) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        BusinessUnit existing = requireUnit(id, organizationId);
        validateParent(request.parentId(), organizationId, existing);

        Long actorId = CurrentUserContext.getCurrentUserId().orElse(null);
        BusinessUnit updated = new BusinessUnit(
                existing.getId(),
                existing.getOrganizationId(),
                existing.getCode(),
                request.name(),
                request.parentId(),
                existing.isActive(),
                existing.getVersion(),
                existing.getCreatedBy(),
                actorId,
                existing.getCreatedAt(),
                null
        );

        BusinessUnit saved = businessUnitRepository.updateDetails(updated, request.version())
                .orElseThrow(() -> new BusinessUnitExceptions.VersionConflict(id));

        auditLogWriter.write(organizationId, actorId, ENTITY_TYPE, id,
                ActionType.UPDATE.name(), toAuditJson(existing), toAuditJson(saved));
        return toResponse(saved);
    }

    @Transactional
    public BusinessUnitResponse activateBusinessUnit(Long id, BusinessUnitStatusRequest request) {
        return changeStatus(id, true, request.version(), ActionType.ACTIVATE);
    }

    @Transactional
    public BusinessUnitResponse deactivateBusinessUnit(Long id, BusinessUnitStatusRequest request) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        BusinessUnit existing = requireUnit(id, organizationId);
        long activeStores = businessUnitRepository.countActiveStores(id);
        if (activeStores > 0) {
            throw new BusinessUnitExceptions.InvalidState(
                    "Business unit " + id + " still has " + activeStores
                            + " active store(s) assigned; reassign or deactivate them first");
        }
        return changeStatus(id, false, request.version(), ActionType.DEACTIVATE);
    }

    @Transactional
    public void deleteBusinessUnit(Long id) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        BusinessUnit existing = requireUnit(id, organizationId);

        long referencingStores = businessUnitRepository.countStoresReferencing(id);
        if (referencingStores > 0) {
            throw new BusinessUnitExceptions.InvalidState(
                    "Business unit " + id + " is referenced by " + referencingStores
                            + " store(s) and cannot be deleted");
        }
        long children = businessUnitRepository.countChildUnits(id);
        if (children > 0) {
            throw new BusinessUnitExceptions.InvalidState(
                    "Business unit " + id + " has " + children + " child business unit(s) and cannot be deleted");
        }

        if (!businessUnitRepository.deleteByIdAndOrganizationId(id, organizationId)) {
            throw new BusinessUnitExceptions.NotFound(id);
        }
        auditLogWriter.write(organizationId, CurrentUserContext.getCurrentUserId().orElse(null),
                ENTITY_TYPE, id, ActionType.DELETE.name(), toAuditJson(existing), null);
    }

    @Transactional(readOnly = true)
    public List<BusinessUnitTreeNode> getBusinessUnitTree() {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        List<BusinessUnit> all = businessUnitRepository.findAllByOrganizationId(organizationId);

        Map<Long, List<BusinessUnit>> childrenByParent = new LinkedHashMap<>();
        List<BusinessUnit> roots = new ArrayList<>();
        for (BusinessUnit unit : all) {
            if (unit.getParentId() == null) {
                roots.add(unit);
            } else {
                childrenByParent.computeIfAbsent(unit.getParentId(), k -> new ArrayList<>()).add(unit);
            }
        }
        // One nesting level by construction: roots get their direct children, children are leaves.
        return roots.stream().map(root -> toTreeNode(root, childrenByParent.get(root.getId()))).toList();
    }

    // ------------------------------------------------------------------ internals

    private BusinessUnitResponse changeStatus(Long id, boolean active, Long expectedVersion, ActionType action) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        BusinessUnit existing = requireUnit(id, organizationId);

        BusinessUnit saved = businessUnitRepository
                .updateStatus(id, organizationId, active, CurrentUserContext.getCurrentUserId().orElse(null),
                        expectedVersion)
                .orElseThrow(() -> new BusinessUnitExceptions.VersionConflict(id));

        auditLogWriter.write(organizationId, CurrentUserContext.getCurrentUserId().orElse(null),
                ENTITY_TYPE, id, action.name(), toAuditJson(existing), toAuditJson(saved));
        return toResponse(saved);
    }

    /**
     * Validates a parent assignment. {@code self} is the unit being updated (null on
     * create). Rules: parent must exist in the same organization; must be a ROOT unit
     * (one nesting level); cannot be the unit itself; and a unit that already has
     * children cannot gain a parent (that would create a third level).
     */
    private void validateParent(Long parentId, Long organizationId, BusinessUnit self) {
        if (parentId == null) {
            return;
        }
        if (self != null) {
            if (parentId.equals(self.getId())) {
                throw new BusinessUnitExceptions.InvalidState("Business unit cannot be its own parent");
            }
            if (businessUnitRepository.countChildUnits(self.getId()) > 0) {
                throw new BusinessUnitExceptions.InvalidState(
                        "Business unit " + self.getId() + " has child units and cannot be nested itself");
            }
        }
        BusinessUnit parent = businessUnitRepository.findByIdAndOrganizationId(parentId, organizationId)
                .orElseThrow(() -> new BusinessUnitExceptions.NotFound(parentId));
        if (parent.getParentId() != null) {
            throw new BusinessUnitExceptions.InvalidState(
                    "Business unit nesting is limited to one level: parent " + parentId + " is itself a child unit");
        }
    }

    private BusinessUnit requireUnit(Long id, Long organizationId) {
        return businessUnitRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new BusinessUnitExceptions.NotFound(id));
    }

    private BusinessUnitTreeNode toTreeNode(BusinessUnit root, List<BusinessUnit> children) {
        return new BusinessUnitTreeNode(
                root.getId(), root.getOrganizationId(), root.getCode(), root.getName(),
                root.getParentId(), root.isActive(), root.getVersion(),
                root.getCreatedAt(), root.getUpdatedAt(),
                children == null ? List.of()
                        : children.stream().map(child -> toTreeNode(child, null)).toList()
        );
    }

    private BusinessUnitResponse toResponse(BusinessUnit unit) {
        return new BusinessUnitResponse(
                unit.getId(),
                unit.getOrganizationId(),
                unit.getCode(),
                unit.getName(),
                unit.getParentId(),
                unit.isActive(),
                unit.getVersion(),
                unit.getCreatedAt(),
                unit.getUpdatedAt()
        );
    }

    private String toAuditJson(BusinessUnit unit) {
        if (unit == null) {
            return null;
        }
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("id", unit.getId());
            payload.put("organizationId", unit.getOrganizationId());
            payload.put("code", unit.getCode());
            payload.put("name", unit.getName());
            payload.put("parentId", unit.getParentId());
            payload.put("isActive", unit.isActive());
            payload.put("version", unit.getVersion());
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            // Audit is best-effort (AuditLogWriter also tolerates non-JSON); keep the action authoritative.
            return String.valueOf(unit.getId());
        }
    }
}
