package com.jvjhs.erp.address.application.service;

import com.jvjhs.erp.address.application.dto.AddressDto.*;
import com.jvjhs.erp.address.domain.model.Address;
import com.jvjhs.erp.address.domain.repository.AddressRepository;
import com.jvjhs.erp.payment.application.dto.PaymentDto;
import com.jvjhs.erp.payment.application.dto.PaymentRefundDto;
import com.jvjhs.erp.payment.domain.model.Refund;
import com.jvjhs.erp.shared.application.dto.PageResponse;
import com.jvjhs.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class AddressService {

    private final AddressRepository addressRepository;

    public AddressService(AddressRepository addressRepository) {
        this.addressRepository = addressRepository;
    }

    @Transactional
    public AddressResponse createAddress(Long targetOrganizationId, CreateAddressRequest request) {
        Long organizationId = CurrentUserContext.resolveWriteOrganizationId(targetOrganizationId);
        OffsetDateTime now = OffsetDateTime.now();
        Boolean isDefault = request.isDefault() != null ? request.isDefault() : false;
        Long createdBy = CurrentUserContext.getCurrentUserId().orElseThrow(() -> new IllegalArgumentException("User not found"));
        Address address = new Address(
                null,
                organizationId,
                null,
                createdBy,
                null,
                request.street(),
                request.city(),
                request.state(),
                request.country(),
                request.postalCode(),
                isDefault,
                now,
                now
        );

        Address saved = addressRepository.save(address);
        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public AddressResponse getAddressById(Long id) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        return addressRepository.findById(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalArgumentException("Address not found with ID: " + id));
    }

    @Transactional(readOnly = true)
    public PageResponse<AddressResponse> getAllAddresses(String Search, int page, int size) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        int offset = page * size;
        PaymentDto.PageResult<Address> pageResult = addressRepository.findAll(organizationId, Search, size, offset);
        List<AddressResponse> content  = pageResult.content().stream()
                .map(this::mapToResponse)
                .toList();
        return PageResponse.of(content, page, size, pageResult.totalElements());
    }

    @Transactional
    public AddressResponse updateAddress(Long id, UpdateAddressRequest request) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        Address existing = addressRepository.findById(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Address not found with ID: " + id));

        Boolean isDefault = request.isDefault() != null ? request.isDefault() : existing.isDefault();
        Long updatedBy = CurrentUserContext.getCurrentUserId().orElseThrow(() -> new IllegalArgumentException("User not found"));
        Address updated = new Address(
                existing.getId(),
                existing.getOrganizationId(),
                existing.getStoreId(),
                existing.getCreatedBy(),
                updatedBy,
                request.street(),
                request.city(),
                request.state(),
                request.country(),
                request.postalCode(),
                isDefault,
                existing.getCreatedAt(),
                OffsetDateTime.now()
        );

        Address saved = addressRepository.save(updated);
        return mapToResponse(saved);
    }

    @Transactional
    public void deleteAddress(Long id) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        addressRepository.findById(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Address not found with ID: " + id));

        boolean deleted = addressRepository.deleteById(id);
        if (!deleted) {
            throw new IllegalArgumentException("Address not found with ID: " + id);
        }
    }

    private AddressResponse mapToResponse(Address address) {
        return new AddressResponse(
                address.getId(),
                address.getOrganizationId(),
                address.getStoreId(),
                address.getCreatedBy(),
                address.getUpdatedBy(),
                address.getStreet(),
                address.getCity(),
                address.getState(),
                address.getCountry(),
                address.getPostalCode(),
                address.isDefault(),
                address.getCreatedAt(),
                address.getUpdatedAt()
        );
    }
}