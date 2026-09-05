package com.none.erp.customer.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.customer.application.dto.CustomerDto;
import com.none.erp.customer.domain.exception.CustomerExceptions;
import com.none.erp.customer.domain.model.Customer;
import com.none.erp.customer.domain.model.CustomerAddress;
import com.none.erp.customer.domain.repository.CustomerRepository;
import com.none.erp.shared.domain.type.ActionType;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class CustomerAddressService {

    private final CustomerRepository repository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public CustomerAddressService(CustomerRepository repository, AuditLogWriter auditLogWriter,
                                  ObjectMapper objectMapper) {
        this.repository = repository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public CustomerDto.AddressResponse addAddress(Long customerId, CustomerDto.CreateAddressRequest request) {
        Customer customer = load(customerId);
        CustomerAddress address = new CustomerAddress(null, customerId, normalize(request.addressType()),
                text(request.line1()), nullable(request.line2()), text(request.city()), text(request.state()),
                nullable(request.stateCode()), text(request.postalCode()), normalize(request.countryCode()),
                nullable(request.country()), request.isDefault(), 0L, OffsetDateTime.now(), OffsetDateTime.now());
        CustomerAddress saved = repository.createAddress(customer.getOrganizationId(), address);
        auditLogWriter.write(customer.getOrganizationId(), currentUserId(), "CUSTOMER_ADDRESS", saved.id(),
                ActionType.CREATE.name(), null, audit(saved));
        return addressResponse(saved);
    }

    @Transactional
    public CustomerDto.AddressResponse updateAddress(Long customerId, Long addressId,
                                                     CustomerDto.UpdateAddressRequest request) {
        Customer customer = load(customerId);
        CustomerAddress existing = repository.findAddress(customer.getOrganizationId(), customerId, addressId)
                .orElseThrow(() -> new CustomerExceptions.NotFound("Customer address", addressId));
        CustomerAddress changed = new CustomerAddress(addressId, customerId, normalize(request.addressType()),
                text(request.line1()), nullable(request.line2()), text(request.city()), text(request.state()),
                nullable(request.stateCode()), text(request.postalCode()), normalize(request.countryCode()),
                nullable(request.country()), request.isDefault(), existing.version(), existing.createdAt(), OffsetDateTime.now());
        CustomerAddress saved = repository.updateAddress(customer.getOrganizationId(), changed, request.expectedVersion())
                .orElseThrow(() -> new CustomerExceptions.VersionConflict(addressId));
        auditLogWriter.write(customer.getOrganizationId(), currentUserId(), "CUSTOMER_ADDRESS", addressId,
                ActionType.UPDATE.name(), audit(existing), audit(saved));
        return addressResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<CustomerDto.AddressResponse> listAddresses(Long customerId) {
        Customer customer = load(customerId);
        return repository.findAddresses(customer.getOrganizationId(), customerId)
                .stream().map(this::addressResponse).toList();
    }

    @Transactional
    public void deleteAddress(Long customerId, Long addressId, Long expectedVersion) {
        Customer customer = load(customerId);
        CustomerAddress existing = repository.findAddress(customer.getOrganizationId(), customerId, addressId)
                .orElseThrow(() -> new CustomerExceptions.NotFound("Customer address", addressId));
        if (!repository.deleteAddress(customer.getOrganizationId(), customerId, addressId, expectedVersion)) {
            throw new CustomerExceptions.VersionConflict(addressId);
        }
        auditLogWriter.write(customer.getOrganizationId(), currentUserId(), "CUSTOMER_ADDRESS", addressId,
                ActionType.DELETE.name(), audit(existing), null);
    }

    private Customer load(Long customerId) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
        return repository.findById(organizationId, customerId)
                .orElseThrow(() -> new CustomerExceptions.NotFound("Customer", customerId));
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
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

    private CustomerDto.AddressResponse addressResponse(CustomerAddress a) {
        return new CustomerDto.AddressResponse(a.id(), a.customerId(), a.addressType(), a.line1(), a.line2(),
                a.city(), a.state(), a.stateCode(), a.postalCode(), a.countryCode(), a.country(), a.isDefault(),
                a.version(), a.createdAt(), a.updatedAt());
    }

    private String audit(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize customer address audit snapshot", e);
        }
    }
}
