package com.none.erp.onboarding.application.service;

import com.none.erp.accounting.contract.ChartOfAccountsProvisioningContract;
import com.none.erp.auth.contract.RoleProvisioningContract;
import com.none.erp.onboarding.application.dto.OnboardingDto;
import com.none.erp.organization.contract.OrganizationContract;
import com.none.erp.store.contract.StoreProvisioningContract;
import com.none.erp.user.contract.UserProvisioningContract;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates an organization together with its first-run artifacts in ONE transaction:
 * the tenant root row, standard chart of accounts, system roles, a first store/branch,
 * and an Organization Admin user. Any failure rolls the organization row back, so a
 * tenant can never be left half-provisioned.
 *
 * <p>This orchestration lives in the onboarding module — not in organization — because
 * depending on the provisioning contracts from the organization module would close
 * pre-existing module cycles (accounting -> purchasing -> store -> licensing ->
 * organization -> accounting, and licensing -> organization -> store -> licensing).
 */
@Service
public class OnboardingOrganizationService {

    private final OrganizationContract organizationContract;
    private final OnboardingProvisioningService provisioningService;

    public OnboardingOrganizationService(OrganizationContract organizationContract,
                                         OnboardingProvisioningService provisioningService) {
        this.organizationContract = organizationContract;
        this.provisioningService = provisioningService;
    }

    @Transactional
    public OnboardingDto.CreateOrganizationResponse createWithOnboarding(
            OnboardingDto.CreateOrganizationRequest request) {
        OrganizationContract.Created organization = organizationContract.create(
                new OrganizationContract.CreateCommand(
                        request.code(), request.name(), request.legalName(),
                        request.baseCurrency(), request.timezone()));

        OnboardingProvisioningService.OnboardingResult onboarding = provisioningService.provision(
                organization.id(),
                organization.code(),
                organization.name(),
                organization.baseCurrency(),
                request.adminUsername(),
                request.adminEmail(),
                request.adminPassword(),
                request.storeCode(),
                request.storeName());

        // The super-admin flow collects the full organization details up front, so this
        // tenant is not in progressive onboarding and should not show the setup banner.
        java.time.OffsetDateTime onboardingCompletedAt =
                organizationContract.completeProfile(organization.id(), organization.legalName());

        return new OnboardingDto.CreateOrganizationResponse(
                new OnboardingDto.OrganizationResponse(
                        organization.id(), organization.code(), organization.name(),
                        organization.legalName(), organization.baseCurrency(),
                        organization.timezone(), organization.active(),
                        organization.createdAt(), organization.updatedAt(),
                        onboardingCompletedAt),
                new OnboardingDto.OnboardingInfo(
                        onboarding.accountsSeeded(),
                        onboarding.rolesCreated(),
                        onboarding.storeId(),
                        onboarding.storeCode(),
                        onboarding.adminUserId(),
                        onboarding.adminUsername(),
                        onboarding.generatedPassword()));
    }
}
