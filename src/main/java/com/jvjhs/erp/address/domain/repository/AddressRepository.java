package com.jvjhs.erp.address.domain.repository;

import com.jvjhs.erp.address.domain.model.Address;

import java.util.List;
import java.util.Optional;
import com.jvjhs.erp.payment.application.dto.PaymentDto.PageResult;
public interface AddressRepository {
    Optional<Address> findById(Long id, Long organizationId);
    PageResult<Address> findAll(Long organizationId, String search, int limit, int offset);
    long count();
    Address save(Address address);
    boolean deleteById(Long id);
}