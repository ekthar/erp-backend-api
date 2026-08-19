package com.ruledbooks.erp.address.domain.repository;

import com.ruledbooks.erp.address.domain.model.Address;

import java.util.List;
import java.util.Optional;

public interface AddressRepository {
    Optional<Address> findById(Long id);
    List<Address> findAll(int limit, int offset);
    long count();
    Address save(Address address);
    boolean deleteById(Long id);
}