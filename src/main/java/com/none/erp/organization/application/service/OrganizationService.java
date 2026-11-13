package com.none.erp.organization.application.service;

import com.none.erp.organization.application.dto.OrganizationDto;
import com.none.erp.organization.application.dto.OrganizationDto.*;
import com.none.erp.organization.domain.exception.OrganizationAlreadyExistsException;
import com.none.erp.organization.domain.model.Organization;
import com.none.erp.organization.domain.repository.OrganizationRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import com.none.erp.shared.domain.type.CurrencyCode;

@Service
public class OrganizationService {

    private final OrganizationRepository organizationRepository;

    public OrganizationService(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    @Transactional
    public OrganizationResponse createOrganization(CreateOrganizationRequest request) {
        CreatedOrganization created = createOrganizationRow(new CreateOrganizationCommand(
                request.code(), request.name(), request.legalName(),
                request.baseCurrency(), request.timezone()));
        return new OrganizationResponse(
                created.id(), created.code(), created.name(), created.legalName(),
                created.baseCurrency(), created.timezone(), created.active(),
                created.createdAt(), created.updatedAt(), created.onboardingCompletedAt());
    }

    /**
     * Row-level creation used by the onboarding module's creation flow. First-run
     * provisioning (chart of accounts, roles, first store, admin user) is orchestrated
     * there in the same transaction, NOT here: the organization module must not depend
     * on the provisioning contracts (that would close module cycles).
     */
    @Transactional
    public CreatedOrganization createOrganizationRow(CreateOrganizationCommand command) {
        String upperCode = command.code().toUpperCase();
        if (organizationRepository.existsByCode(upperCode)) {
            throw new OrganizationAlreadyExistsException(upperCode);
        }

        OffsetDateTime now = OffsetDateTime.now();
        Organization organization = new Organization(
                null,
                upperCode,
                command.name(),
                command.legalName(),
                command.baseCurrency() != null ? command.baseCurrency() : CurrencyCode.INR.code(),
                command.timezone() != null ? command.timezone() : "Asia/Kolkata",
                true,
                now,
                now,
                null
        );

        Organization saved = organizationRepository.save(organization);
        return new CreatedOrganization(
                saved.getId(), saved.getCode(), saved.getName(), saved.getLegalName(),
                saved.getBaseCurrency(), saved.getTimezone(), saved.isActive(),
                saved.getCreatedAt(), saved.getUpdatedAt(), saved.getOnboardingCompletedAt());
    }

    @Transactional(readOnly = true)
    public Optional<String> findCodeById(Long organizationId) {
        return organizationRepository.findById(organizationId).map(Organization::getCode);
    }

    @Transactional(readOnly = true)
    public boolean existsByCode(String code) {
        return organizationRepository.existsByCode(code);
    }

    @Transactional(readOnly = true)
    public OrganizationResponse getOrganizationById(Long id) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        return organizationRepository.findByIdAndOrganizationId(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalArgumentException("Organization not found"));
    }

    @Transactional(readOnly = true)
    public PageResponse<OrganizationResponse> getAllOrganizations(String search, int page, int size) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        int offset = page * size;
        ResponseDto.PageResult<Organization> pageResult = organizationRepository.findAll(organizationId, search, size, offset);
        List<OrganizationDto.OrganizationResponse> content  = pageResult.content().stream()
                .map(this::mapToResponse)
                .toList();
        return PageResponse.of(content, page, size, pageResult.totalElements());
    }

    @Transactional
    public OrganizationResponse updateOrganization(Long id, UpdateOrganizationRequest request) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        Organization existing = organizationRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Organization not found"));

        boolean activeStatus = request.isActive() != null ? request.isActive() : existing.isActive();

        Organization updated = new Organization(
                existing.getId(),
                existing.getCode(),
                request.name(),
                request.legalName(),
                request.baseCurrency() != null ? request.baseCurrency() : existing.getBaseCurrency(),
                request.timezone() != null ? request.timezone() : existing.getTimezone(),
                activeStatus,
                existing.getCreatedAt(),
                OffsetDateTime.now(),
                existing.getOnboardingCompletedAt()
        );

        Organization saved = organizationRepository.save(updated);
        return mapToResponse(saved);
    }

    /**
     * Completes progressive onboarding from the authenticated organization context:
     * persists the legal name collected during activation and stamps the completion
     * time. Idempotent — completing twice keeps the first completion timestamp.
     */
    @Transactional
    public OrganizationResponse completeProfile(Long id, String legalName) {
        Long organizationId = CurrentUserContext.getEffectiveOrganizationId();
        Organization existing = organizationRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Organization not found"));

        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime completedAt = existing.getOnboardingCompletedAt() != null
                ? existing.getOnboardingCompletedAt()
                : now;
        String resolvedLegalName = legalName != null && !legalName.isBlank()
                ? legalName.trim()
                : existing.getLegalName();

        Organization updated = new Organization(
                existing.getId(),
                existing.getCode(),
                existing.getName(),
                resolvedLegalName,
                existing.getBaseCurrency(),
                existing.getTimezone(),
                existing.isActive(),
                existing.getCreatedAt(),
                now,
                completedAt
        );

        return mapToResponse(organizationRepository.save(updated));
    }

    @Transactional(readOnly = true)
    public Optional<OrganizationResponse> findById(Long id) {
        return organizationRepository.findById(id).map(this::mapToResponse);
    }

    private OrganizationResponse mapToResponse(Organization org) {
        return new OrganizationResponse(
                org.getId(),
                org.getCode(),
                org.getName(),
                org.getLegalName(),
                org.getBaseCurrency(),
                org.getTimezone(),
                org.isActive(),
                org.getCreatedAt(),
                org.getUpdatedAt(),
                org.getOnboardingCompletedAt()
        );
    }

    /** Raw projection of a saved organization row, shared with the onboarding contract. */
    public record CreatedOrganization(
            Long id, String code, String name, String legalName, String baseCurrency,
            String timezone, Boolean active, OffsetDateTime createdAt, OffsetDateTime updatedAt,
            OffsetDateTime onboardingCompletedAt) {
    }

    public record CreateOrganizationCommand(
            String code, String name, String legalName, String baseCurrency, String timezone) {
    }
}
