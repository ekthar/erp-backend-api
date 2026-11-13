package com.none.erp.organization.contract;

import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Cross-module port for organization identity lookups. Consumers (e.g. the licensing
 * module's license payload) depend on this contract instead of the organization module's
 * internals.
 */
public interface OrganizationContract {

    /** The organization code for the given id, if the organization exists. */
    Optional<String> findCodeById(Long organizationId);

    /** Whether an organization already uses this code (used to allocate generated codes). */
    boolean existsByCode(String code);

    /**
     * Creates the tenant root row. Used by the onboarding module's creation flow, which
     * orchestrates first-run provisioning in the same transaction; the organization module
     * itself must not depend on the provisioning contracts (that would close module cycles:
     * accounting -> purchasing -> store -> licensing -> organization -> accounting).
     */
    Created create(CreateCommand command);

    /** Read model needed by the post-signup business-profile activation. */
    Optional<Profile> findProfile(Long organizationId);

    /**
     * Persists the legal name collected during activation and marks progressive onboarding
     * complete. Returns the completion timestamp (idempotent for an already-complete org).
     */
    OffsetDateTime completeProfile(Long organizationId, String legalName);

    /** Creation command; null currency/timezone means the module defaults (INR / Asia/Kolkata). */
    record CreateCommand(String code, String name, String legalName, String baseCurrency, String timezone) {
    }

    /** Created organization projection carrying what onboarding needs to provision. */
    record Created(Long id, String code, String name, String legalName, String baseCurrency,
                   String timezone, boolean active, OffsetDateTime createdAt,
                   OffsetDateTime updatedAt, OffsetDateTime onboardingCompletedAt) {
    }

    /** Profile view used to prefill and complete activation. */
    record Profile(Long id, String code, String name, String legalName,
                   String baseCurrency, String timezone,
                   OffsetDateTime onboardingCompletedAt) {
    }
}
