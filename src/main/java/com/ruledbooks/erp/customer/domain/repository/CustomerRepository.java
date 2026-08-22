package com.ruledbooks.erp.customer.domain.repository;

import com.ruledbooks.erp.customer.domain.model.Customer;
import com.ruledbooks.erp.customer.domain.model.CustomerAddress;
import com.ruledbooks.erp.customer.domain.model.CustomerGroup;
import com.ruledbooks.erp.shared.application.dto.PageResponse;

import java.util.List;
import java.util.Optional;

public interface CustomerRepository {
    boolean codeExists(Long organizationId, String code, Long excludingId);
    boolean groupExists(Long organizationId, Long groupId);
    Customer create(Customer customer);
    Optional<Customer> findById(Long organizationId, Long id);
    List<Customer> findAll(Long organizationId, String search, Boolean active, int limit, int offset);
    long count(Long organizationId, String search, Boolean active);
    Optional<Customer> update(Customer customer, Long expectedVersion);
    Optional<Customer> updateStatus(Long organizationId, Long id, boolean active, Long expectedVersion);

    CustomerGroup createGroup(CustomerGroup group);
    Optional<CustomerGroup> findGroup(Long organizationId, Long id);
    List<CustomerGroup> findGroups(Long organizationId, int limit, int offset);
    long countGroups(Long organizationId);
    boolean groupNameExists(Long organizationId, String name, Long excludingId);
    Optional<CustomerGroup> updateGroup(CustomerGroup group, Long expectedVersion);

    CustomerAddress createAddress(Long organizationId, CustomerAddress address);
    Optional<CustomerAddress> findAddress(Long organizationId, Long customerId, Long addressId);
    List<CustomerAddress> findAddresses(Long organizationId, Long customerId);
    Optional<CustomerAddress> updateAddress(Long organizationId, CustomerAddress address, Long expectedVersion);
    boolean deleteAddress(Long organizationId, Long customerId, Long addressId, Long expectedVersion);
    boolean clearDefaultAddresses(Long organizationId, Long customerId, Long excludingId);
}
