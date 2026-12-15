package com.none.erp.customer.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.customer.application.dto.CustomerDto;
import com.none.erp.customer.domain.exception.CustomerExceptions;
import com.none.erp.customer.domain.model.CustomerGroup;
import com.none.erp.customer.domain.repository.CustomerRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.domain.type.ActionType;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;

@Service
public class CustomerGroupService {

    private final CustomerRepository repository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public CustomerGroupService(CustomerRepository repository, AuditLogWriter auditLogWriter,
                                ObjectMapper objectMapper) {
        this.repository = repository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public CustomerDto.GroupResponse createGroup(CustomerDto.CreateGroupRequest request) {
        Long organizationId = requiredOrganizationId();
        String name = text(request.name());
        if (repository.groupNameExists(organizationId, name, null)) {
            throw new CustomerExceptions.AlreadyExists("Customer group already exists: " + name);
        }
        OffsetDateTime now = OffsetDateTime.now();
        CustomerGroup saved = repository.createGroup(new CustomerGroup(null, organizationId, name,
                request.priceListId(), percent(request.discountPercent()), 0L, now, now, currentUserId(), currentUserId()));
        auditLogWriter.write(organizationId, currentUserId(), "CUSTOMER_GROUP", saved.id(),
                ActionType.CREATE.name(), null, audit(saved));
        return groupResponse(saved);
    }

    @Transactional(readOnly = true)
    public CustomerDto.GroupResponse getGroup(Long id) {
        return groupResponse(repository.findGroup(effectiveOrganizationId(), id)
                .orElseThrow(() -> new CustomerExceptions.NotFound("Customer group", id)));
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerDto.GroupResponse> listGroups(int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();
        return PageResponse.of(
                repository.findGroups(organizationId, size, page * size).stream().map(this::groupResponse).toList(),
                page, size, repository.countGroups(organizationId));
    }

    @Transactional
    public CustomerDto.GroupResponse updateGroup(Long id, CustomerDto.UpdateGroupRequest request) {
        Long organizationId = requiredOrganizationId();
        CustomerGroup existing = repository.findGroup(organizationId, id)
                .orElseThrow(() -> new CustomerExceptions.NotFound("Customer group", id));
        String name = text(request.name());
        if (repository.groupNameExists(organizationId, name, id)) {
            throw new CustomerExceptions.AlreadyExists("Customer group already exists: " + name);
        }
        CustomerGroup changed = new CustomerGroup(id, organizationId, name, request.priceListId(),
                percent(request.discountPercent()), existing.version(), existing.createdAt(), OffsetDateTime.now(),
                existing.createdBy(), currentUserId());
        CustomerGroup saved = repository.updateGroup(changed, request.expectedVersion())
                .orElseThrow(() -> new CustomerExceptions.VersionConflict(id));
        auditLogWriter.write(organizationId, currentUserId(), "CUSTOMER_GROUP", id, ActionType.UPDATE.name(),
                audit(existing), audit(saved));
        return groupResponse(saved);
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String text(String value) {
        return value.trim();
    }

    private BigDecimal percent(BigDecimal value) {
        if (value.compareTo(new BigDecimal("100.00")) > 0) {
            throw new CustomerExceptions.Conflict("Discount percent cannot exceed 100");
        }
        try {
            return value.setScale(4, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new CustomerExceptions.Conflict("Discount percent must have at most four decimal places");
        }
    }

    private CustomerDto.GroupResponse groupResponse(CustomerGroup g) {
        return new CustomerDto.GroupResponse(g.id(), g.organizationId(), g.name(), g.priceListId(),
                g.discountPercent(), g.version(), g.createdAt(), g.updatedAt());
    }

    private String audit(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize customer group audit snapshot", e);
        }
    }
}
