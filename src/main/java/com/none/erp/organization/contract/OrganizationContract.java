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

    /**
     * Creates the tenant root row. Used by the onboarding module's creation flow, which
     * orchestrates first-run provisioning in the same transaction; the organization module
     * itself must not depend on the provisioning contracts (that would close module cycles:
     * accounting -> purchasing -> store -> licensing -> organization -> accounting).
     */
    Created create(CreateCommand command);

    /** Creation command; null currency/timezone means the module defaults (INR / Asia/Kolkata). */
    record CreateCommand(String code, String name, String legalName, String baseCurrency, String timezone) {
    }

    /** Created organization projection carrying what onboarding needs to provision. */
    record Created(Long id, String code, String name, String legalName, String baseCurrency,
                   String timezone, boolean active, java.time.OffsetDateTime createdAt,
                   java.time.OffsetDateTime updatedAt) {
    }
}
