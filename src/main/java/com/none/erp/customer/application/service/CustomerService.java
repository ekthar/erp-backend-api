package com.none.erp.customer.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.customer.application.dto.CustomerDto;
import com.none.erp.customer.domain.exception.CustomerExceptions;
import com.none.erp.customer.domain.model.Customer;
import com.none.erp.customer.domain.model.CustomerAddress;
import com.none.erp.customer.domain.repository.CustomerRepository;
import com.none.erp.customer.event.CustomerUpdatedEvent;
import com.none.erp.outbox.application.OutboxEventAppender;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.domain.type.ActionType;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.audit.SensitiveReadAuditor;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class CustomerService {

    private final CustomerRepository repository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;
    private final OutboxEventAppender outboxEventAppender;
    private final SensitiveReadAuditor sensitiveReadAuditor;

    public CustomerService(CustomerRepository repository, AuditLogWriter auditLogWriter, ObjectMapper objectMapper,
                           OutboxEventAppender outboxEventAppender, SensitiveReadAuditor sensitiveReadAuditor) {
        this.repository = repository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
        this.outboxEventAppender = outboxEventAppender;
        this.sensitiveReadAuditor = sensitiveReadAuditor;
    }

    @Transactional
    public CustomerDto.CustomerResponse create(CustomerDto.CreateCustomerRequest request) {
        Long organizationId = requiredOrganizationId();
        String code = normalize(request.code());
        if (repository.codeExists(organizationId, code, null)) {
            throw new CustomerExceptions.AlreadyExists("Customer code already exists: " + code);
        }
        validateGroup(organizationId, request.customerGroupId());
        OffsetDateTime now = OffsetDateTime.now();
        Customer customer = new Customer(null, organizationId, code, text(request.legalName()),
                text(request.displayName()), nullable(request.taxNumber()), nullable(request.phone()),
                nullable(request.email()), request.customerGroupId(), money(request.creditLimit()),
                request.creditDays(), customerType(request.customerType()),
                Boolean.TRUE.equals(request.billWiseEnabled()), nullable(request.routeCode()),
                Boolean.TRUE.equals(request.ecommerceFlag()), true, 0L, now, now,
                currentUserId(), currentUserId(), List.of());
        Customer saved = repository.create(customer);
        auditLogWriter.write(organizationId, currentUserId(), "CUSTOMER", saved.getId(),
                ActionType.CREATE.name(), null, audit(saved));
        return response(saved);
    }

    @Transactional(readOnly = true)
    public CustomerDto.CustomerResponse get(Long id) {
        CustomerDto.CustomerResponse response = response(repository.findById(effectiveOrganizationId(), id)
                .orElseThrow(() -> new CustomerExceptions.NotFound("Customer", id)));
        // Customer master data carries personal contact details: the read itself is audited.
        sensitiveReadAuditor.recordRead("CUSTOMER", id);
        return response;
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerDto.CustomerResponse> list(String search, Boolean active, int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();
        List<CustomerDto.CustomerResponse> content = repository
                .findAll(organizationId, search, active, size, page * size).stream().map(this::response).toList();
        // Bulk reads expose every contact record on the page; audit the read as a whole.
        sensitiveReadAuditor.recordListRead("CUSTOMER", content.size());
        return PageResponse.of(content, page, size, repository.count(organizationId, search, active));
    }

    @Transactional
    public CustomerDto.CustomerResponse update(Long id, CustomerDto.UpdateCustomerRequest request) {
        Long organizationId = requiredOrganizationId();
        Customer existing = load(id);
        validateGroup(organizationId, request.customerGroupId());
        Customer changed = new Customer(id, organizationId, existing.getCode(), text(request.legalName()),
                text(request.displayName()), nullable(request.taxNumber()), nullable(request.phone()),
                nullable(request.email()), request.customerGroupId(), money(request.creditLimit()),
                request.creditDays(), customerType(request.customerType()),
                Boolean.TRUE.equals(request.billWiseEnabled()), nullable(request.routeCode()),
                Boolean.TRUE.equals(request.ecommerceFlag()), request.active(), existing.getVersion(),
                existing.getCreatedAt(), OffsetDateTime.now(), existing.getCreatedBy(), currentUserId(),
                existing.getAddresses());
        Customer saved = repository.update(changed, request.expectedVersion())
                .orElseThrow(() -> new CustomerExceptions.VersionConflict(id));
        auditLogWriter.write(organizationId, currentUserId(), "CUSTOMER", id, ActionType.UPDATE.name(),
                audit(existing), audit(saved));
        outboxEventAppender.append(new CustomerUpdatedEvent(
                saved.getOrganizationId(), saved.getId(), saved.getCode(), saved.getLegalName(),
                saved.getDisplayName(), saved.getTaxNumber(), saved.getPhone(), saved.getEmail(),
                saved.getCustomerGroupId(), saved.getCreditLimit(), saved.getCreditDays(), saved.isActive(),
                saved.getVersion(), saved.getUpdatedAt()));
        return response(saved);
    }

    @Transactional
    public CustomerDto.CustomerResponse changeStatus(Long id, boolean active, CustomerDto.StatusChangeRequest request) {
        Long organizationId = requiredOrganizationId();
        Customer existing = load(id);
        Customer saved = repository.updateStatus(organizationId, id, active, request.expectedVersion())
                .orElseThrow(() -> new CustomerExceptions.VersionConflict(id));
        auditLogWriter.write(organizationId, currentUserId(), "CUSTOMER", id,
                active ? ActionType.ACTIVATE.name() : ActionType.DEACTIVATE.name(), audit(existing), audit(saved));
        return response(saved);
    }

    private Customer load(Long id) {
        return repository.findById(requiredOrganizationId(), id)
                .orElseThrow(() -> new CustomerExceptions.NotFound("Customer", id));
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String audit(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize customer audit snapshot", e);
        }
    }

    private void validateGroup(Long organizationId, Long groupId) {
        if (groupId != null && !repository.groupExists(organizationId, groupId)) {
            throw new CustomerExceptions.NotFound("Customer group", groupId);
        }
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new);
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

    /** Customer type defaults to B2C when omitted; values are uppercased (B2B/B2C). */
    private String customerType(String value) {
        return value == null || value.isBlank() ? "B2C" : value.trim().toUpperCase(Locale.ROOT);
    }

    private BigDecimal money(BigDecimal value) {
        try {
            return value.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new CustomerExceptions.Conflict("Money values must have at most two decimal places");
        }
    }

    private CustomerDto.CustomerResponse response(Customer c) {
        return new CustomerDto.CustomerResponse(c.getId(), c.getOrganizationId(), c.getCode(), c.getLegalName(),
                c.getDisplayName(), c.getTaxNumber(), c.getPhone(), c.getEmail(), c.getCustomerGroupId(),
                c.getCreditLimit(), c.getCreditDays(), c.getCustomerType(), c.isBillWiseEnabled(),
                c.getRouteCode(), c.isEcommerceFlag(), c.isActive(), c.getVersion(), c.getCreatedAt(),
                c.getUpdatedAt(), c.getAddresses().stream().map(this::addressResponse).toList());
    }

    private CustomerDto.AddressResponse addressResponse(CustomerAddress a) {
        return new CustomerDto.AddressResponse(a.id(), a.customerId(), a.addressType(), a.line1(), a.line2(),
                a.city(), a.state(), a.stateCode(), a.postalCode(), a.countryCode(), a.country(), a.isDefault(),
                a.version(), a.createdAt(), a.updatedAt());
    }
}
