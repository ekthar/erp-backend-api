package com.none.erp.address.domain.repository;

import com.none.erp.address.domain.model.Address;

import java.util.Optional;
import com.none.erp.shared.application.dto.ResponseDto;

public interface AddressRepository {
    Optional<Address> findById(Long id, Long organizationId);
    ResponseDto.PageResult<Address> findAll(Long organizationId, String search, int limit, int offset);
    long count();
    Address save(Address address);
    boolean deleteById(Long id);
    boolean deleteByIdAndOrganizationId(Long id, Long organizationId);
}