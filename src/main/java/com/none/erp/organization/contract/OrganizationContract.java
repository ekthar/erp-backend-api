package com.none.erp.organization.contract;

import java.util.Optional;

/**
 * Cross-module port for organization identity lookups. Consumers (e.g. the licensing
 * module's license payload) depend on this contract instead of the organization module's
 * internals.
 */
public interface OrganizationContract {

    /** The organization code for the given id, if the organization exists. */
    Optional<String> findCodeById(Long organizationId);
}
