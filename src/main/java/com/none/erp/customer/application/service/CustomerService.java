package com.none.erp.customer.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.customer.application.dto.CustomerDto;
import com.none.erp.customer.domain.exception.CustomerExceptions;
import com.none.erp.customer.domain.model.Customer;
import com.none.erp.customer.domain.model.CustomerAddress;
import com.none.erp.customer.domain.model.CustomerGroup;
import com.none.erp.customer.domain.repository.CustomerRepository;
import com.none.erp.customer.event.CustomerUpdatedEvent;
import com.none.erp.outbox.application.OutboxEventAppender;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class CustomerService {
    private static final int MAX_PAGE_SIZE = 100;
    private final CustomerRepository repository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;
    private final OutboxEventAppender outboxEventAppender;

    public CustomerService(CustomerRepository repository, AuditLogWriter auditLogWriter, ObjectMapper objectMapper,
                           OutboxEventAppender outboxEventAppender) {
        this.repository = repository; this.auditLogWriter = auditLogWriter; this.objectMapper = objectMapper;
        this.outboxEventAppender = outboxEventAppender;
    }

    @Transactional
    public CustomerDto.CustomerResponse create(CustomerDto.CreateCustomerRequest request) {
        Long organizationId = requiredOrganizationId();
        String code = normalizeCode(request.code());
        if (repository.codeExists(organizationId, code, null)) throw new CustomerExceptions.AlreadyExists("Customer code already exists: " + code);
        validateGroup(organizationId, request.customerGroupId());
        OffsetDateTime now = OffsetDateTime.now();
        Customer customer = new Customer(null, organizationId, code, text(request.legalName()), text(request.displayName()),
                nullable(request.taxNumber()), nullable(request.phone()), nullable(request.email()), request.customerGroupId(),
                money(request.creditLimit()), request.creditDays(), true, 0L, now, now, currentUserId(), currentUserId(), List.of());
        Customer saved = repository.create(customer);
        auditLogWriter.write(organizationId, currentUserId(), "CUSTOMER", saved.getId(), "CREATE", null, audit(saved));
        return response(saved);
    }

    @Transactional(readOnly = true)
    public CustomerDto.CustomerResponse get(Long id) { return response(repository.findById(effectiveOrganizationId(), id).orElseThrow(() -> new CustomerExceptions.NotFound("Customer", id))); }

    @Transactional(readOnly = true)
    public PageResponse<CustomerDto.CustomerResponse> list(String search, Boolean active, int page, int size) {
        validatePage(page, size); Long organizationId = effectiveOrganizationId();
        List<CustomerDto.CustomerResponse> content = repository.findAll(organizationId, search, active, size, page * size).stream().map(this::response).toList();
        return PageResponse.of(content, page, size, repository.count(organizationId, search, active));
    }

    @Transactional
    public CustomerDto.CustomerResponse update(Long id, CustomerDto.UpdateCustomerRequest request) {
        Long organizationId = requiredOrganizationId(); Customer existing = load(id);
        validateGroup(organizationId, request.customerGroupId());
        Customer changed = new Customer(id, organizationId, existing.getCode(), text(request.legalName()), text(request.displayName()),
                nullable(request.taxNumber()), nullable(request.phone()), nullable(request.email()), request.customerGroupId(),
                money(request.creditLimit()), request.creditDays(), request.active(), existing.getVersion(), existing.getCreatedAt(), OffsetDateTime.now(), existing.getCreatedBy(), currentUserId(), existing.getAddresses());
        Customer saved = repository.update(changed, request.expectedVersion()).orElseThrow(() -> new CustomerExceptions.VersionConflict(id));
        auditLogWriter.write(organizationId, currentUserId(), "CUSTOMER", id, "UPDATE", audit(existing), audit(saved));
        outboxEventAppender.append(new CustomerUpdatedEvent(
                saved.getOrganizationId(), saved.getId(), saved.getCode(), saved.getLegalName(), saved.getDisplayName(),
                saved.getTaxNumber(), saved.getPhone(), saved.getEmail(), saved.getCustomerGroupId(),
                saved.getCreditLimit(), saved.getCreditDays(), saved.isActive(), saved.getVersion(), saved.getUpdatedAt()));
        return response(saved);
    }

    @Transactional
    public CustomerDto.CustomerResponse changeStatus(Long id, boolean active, CustomerDto.StatusChangeRequest request) {
        Long organizationId = requiredOrganizationId(); Customer existing = load(id);
        Customer saved = repository.updateStatus(organizationId, id, active, request.expectedVersion()).orElseThrow(() -> new CustomerExceptions.VersionConflict(id));
        auditLogWriter.write(organizationId, currentUserId(), "CUSTOMER", id, active ? "ACTIVATE" : "DEACTIVATE", audit(existing), audit(saved));
        return response(saved);
    }

    @Transactional
    public CustomerDto.GroupResponse createGroup(CustomerDto.CreateGroupRequest request) {
        Long organizationId = requiredOrganizationId(); String name = text(request.name());
        if (repository.groupNameExists(organizationId, name, null)) throw new CustomerExceptions.AlreadyExists("Customer group already exists: " + name);
        OffsetDateTime now = OffsetDateTime.now();
        CustomerGroup saved = repository.createGroup(new CustomerGroup(null, organizationId, name, request.priceListId(), percent(request.discountPercent()), 0L, now, now, currentUserId(), currentUserId()));
        auditLogWriter.write(organizationId, currentUserId(), "CUSTOMER_GROUP", saved.id(), "CREATE", null, audit(saved));
        return groupResponse(saved);
    }

    @Transactional(readOnly = true)
    public CustomerDto.GroupResponse getGroup(Long id) { return groupResponse(repository.findGroup(effectiveOrganizationId(), id).orElseThrow(() -> new CustomerExceptions.NotFound("Customer group", id))); }

    @Transactional(readOnly = true)
    public PageResponse<CustomerDto.GroupResponse> listGroups(int page, int size) {
        validatePage(page, size); Long organizationId = effectiveOrganizationId();
        return PageResponse.of(repository.findGroups(organizationId, size, page * size).stream().map(this::groupResponse).toList(), page, size, repository.countGroups(organizationId));
    }

    @Transactional
    public CustomerDto.GroupResponse updateGroup(Long id, CustomerDto.UpdateGroupRequest request) {
        Long organizationId = requiredOrganizationId(); CustomerGroup existing = repository.findGroup(organizationId, id).orElseThrow(() -> new CustomerExceptions.NotFound("Customer group", id));
        String name = text(request.name());
        if (repository.groupNameExists(organizationId, name, id)) throw new CustomerExceptions.AlreadyExists("Customer group already exists: " + name);
        CustomerGroup changed = new CustomerGroup(id, organizationId, name, request.priceListId(), percent(request.discountPercent()), existing.version(), existing.createdAt(), OffsetDateTime.now(), existing.createdBy(), currentUserId());
        CustomerGroup saved = repository.updateGroup(changed, request.expectedVersion()).orElseThrow(() -> new CustomerExceptions.VersionConflict(id));
        auditLogWriter.write(organizationId, currentUserId(), "CUSTOMER_GROUP", id, "UPDATE", audit(existing), audit(saved));
        return groupResponse(saved);
    }

    @Transactional
    public CustomerDto.AddressResponse addAddress(Long customerId, CustomerDto.CreateAddressRequest request) {
        Customer customer = load(customerId); OffsetDateTime now = OffsetDateTime.now();
        CustomerAddress address = new CustomerAddress(null, customerId, normalize(request.addressType()), text(request.line1()), nullable(request.line2()), text(request.city()), text(request.state()), nullable(request.stateCode()), text(request.postalCode()), normalize(request.countryCode()), request.isDefault(), 0L, now, now);
        CustomerAddress saved = repository.createAddress(customer.getOrganizationId(), address);
        auditLogWriter.write(customer.getOrganizationId(), currentUserId(), "CUSTOMER_ADDRESS", saved.id(), "CREATE", null, audit(saved));
        return addressResponse(saved);
    }

    @Transactional
    public CustomerDto.AddressResponse updateAddress(Long customerId, Long addressId, CustomerDto.UpdateAddressRequest request) {
        Customer customer = load(customerId); CustomerAddress existing = repository.findAddress(customer.getOrganizationId(), customerId, addressId).orElseThrow(() -> new CustomerExceptions.NotFound("Customer address", addressId));
        CustomerAddress changed = new CustomerAddress(addressId, customerId, normalize(request.addressType()), text(request.line1()), nullable(request.line2()), text(request.city()), text(request.state()), nullable(request.stateCode()), text(request.postalCode()), normalize(request.countryCode()), request.isDefault(), existing.version(), existing.createdAt(), OffsetDateTime.now());
        CustomerAddress saved = repository.updateAddress(customer.getOrganizationId(), changed, request.expectedVersion()).orElseThrow(() -> new CustomerExceptions.VersionConflict(addressId));
        auditLogWriter.write(customer.getOrganizationId(), currentUserId(), "CUSTOMER_ADDRESS", addressId, "UPDATE", audit(existing), audit(saved));
        return addressResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<CustomerDto.AddressResponse> listAddresses(Long customerId) { Customer customer = load(customerId); return repository.findAddresses(customer.getOrganizationId(), customerId).stream().map(this::addressResponse).toList(); }

    @Transactional
    public void deleteAddress(Long customerId, Long addressId, Long expectedVersion) {
        Customer customer = load(customerId);
        CustomerAddress existing = repository.findAddress(customer.getOrganizationId(), customerId, addressId).orElseThrow(() -> new CustomerExceptions.NotFound("Customer address", addressId));
        if (!repository.deleteAddress(customer.getOrganizationId(), customerId, addressId, expectedVersion)) throw new CustomerExceptions.VersionConflict(addressId);
        auditLogWriter.write(customer.getOrganizationId(), currentUserId(), "CUSTOMER_ADDRESS", addressId, "DELETE", audit(existing), null);
    }

    private Customer load(Long id) { return repository.findById(requiredOrganizationId(), id).orElseThrow(() -> new CustomerExceptions.NotFound("Customer", id)); }
    private void validateGroup(Long organizationId, Long groupId) { if (groupId != null && !repository.groupExists(organizationId, groupId)) throw new CustomerExceptions.NotFound("Customer group", groupId); }
    private Long requiredOrganizationId() { return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new); }
    private Long effectiveOrganizationId() { return CurrentUserContext.getEffectiveOrganizationId(); }
    private Long currentUserId() { return CurrentUserContext.getCurrentUserId().orElse(null); }
    private String text(String value) { return value.trim(); }
    private String nullable(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private String normalize(String value) { return value.trim().toUpperCase(Locale.ROOT); }
    private String normalizeCode(String value) { return normalize(value); }
    private BigDecimal money(BigDecimal value) {
        try { return value.setScale(2, RoundingMode.UNNECESSARY); }
        catch (ArithmeticException e) { throw new CustomerExceptions.Conflict("Money values must have at most two decimal places"); }
    }
    private BigDecimal percent(BigDecimal value) {
        if (value.compareTo(new BigDecimal("100.00")) > 0) throw new CustomerExceptions.Conflict("Discount percent cannot exceed 100");
        try { return value.setScale(4, RoundingMode.UNNECESSARY); }
        catch (ArithmeticException e) { throw new CustomerExceptions.Conflict("Discount percent must have at most four decimal places"); }
    }
    private void validatePage(int page, int size) { if (page < 0 || size <= 0 || size > MAX_PAGE_SIZE) throw new IllegalArgumentException("Page must be >= 0 and size must be between 1 and " + MAX_PAGE_SIZE); }

    private CustomerDto.CustomerResponse response(Customer c) { return new CustomerDto.CustomerResponse(c.getId(), c.getOrganizationId(), c.getCode(), c.getLegalName(), c.getDisplayName(), c.getTaxNumber(), c.getPhone(), c.getEmail(), c.getCustomerGroupId(), c.getCreditLimit(), c.getCreditDays(), c.isActive(), c.getVersion(), c.getCreatedAt(), c.getUpdatedAt(), c.getAddresses().stream().map(this::addressResponse).toList()); }
    private CustomerDto.GroupResponse groupResponse(CustomerGroup g) { return new CustomerDto.GroupResponse(g.id(), g.organizationId(), g.name(), g.priceListId(), g.discountPercent(), g.version(), g.createdAt(), g.updatedAt()); }
    private CustomerDto.AddressResponse addressResponse(CustomerAddress a) { return new CustomerDto.AddressResponse(a.id(), a.customerId(), a.addressType(), a.line1(), a.line2(), a.city(), a.state(), a.stateCode(), a.postalCode(), a.countryCode(), a.isDefault(), a.version(), a.createdAt(), a.updatedAt()); }
    private String audit(Object value) { try { return objectMapper.writeValueAsString(value); } catch (JsonProcessingException e) { throw new IllegalStateException("Unable to serialize customer audit snapshot", e); } }
}
