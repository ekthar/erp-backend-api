package com.none.erp.organization.application.service;

import com.none.erp.organization.contract.OrganizationContract;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Contract adapter exposing organization identity and row-level creation to consumers
 * (licensing payload, the onboarding module's creation flow). Delegates to
 * {@link OrganizationService} and joins the caller's transaction (REQUIRED), so
 * provisioning failures roll the org row back.
 */
@Service
public class OrganizationContractImpl implements OrganizationContract {

    private final OrganizationService organizationService;

    public OrganizationContractImpl(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @Override
    public Optional<String> findCodeById(Long organizationId) {
        return organizationService.findCodeById(organizationId);
    }

    @Override
    public Created create(CreateCommand command) {
        OrganizationService.CreatedOrganization created =
                organizationService.createOrganizationRow(new OrganizationService.CreateOrganizationCommand(
                        command.code(), command.name(), command.legalName(),
                        command.baseCurrency(), command.timezone()));
        return new Created(created.id(), created.code(), created.name(), created.legalName(),
                created.baseCurrency(), created.timezone(), created.active(),
                created.createdAt(), created.updatedAt());
    }
}
