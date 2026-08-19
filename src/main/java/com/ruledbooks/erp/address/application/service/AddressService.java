package com.ruledbooks.erp.address.application.service;

import com.ruledbooks.erp.address.application.dto.AddressDto.*;
import com.ruledbooks.erp.address.domain.model.Address;
import com.ruledbooks.erp.address.domain.repository.AddressRepository;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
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
    public AddressResponse createAddress(CreateAddressRequest request) {
        OffsetDateTime now = OffsetDateTime.now();
        Boolean isDefault = request.isDefault() != null ? request.isDefault() : false;

        Address address = new Address(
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
        return addressRepository.findById(id)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalArgumentException("Address not found with ID: " + id));
    }

    @Transactional(readOnly = true)
    public PageResponse<AddressResponse> getAllAddresses(int page, int size) {
        int offset = page * size;
        long totalElements = addressRepository.count();
        List<Address> addresses = addressRepository.findAll(size, offset);

        List<AddressResponse> content = addresses.stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    @Transactional
    public AddressResponse updateAddress(Long id, UpdateAddressRequest request) {
        Address existing = addressRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Address not found with ID: " + id));

        Boolean isDefault = request.isDefault() != null ? request.isDefault() : existing.isDefault();

        Address updated = new Address(
                existing.getId(),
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
        boolean deleted = addressRepository.deleteById(id);
        if (!deleted) {
            throw new IllegalArgumentException("Address not found with ID: " + id);
        }
    }

    private AddressResponse mapToResponse(Address address) {
        return new AddressResponse(
                address.getId(),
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