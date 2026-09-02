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
import com.none.erp.shared.domain.type.CurrencyCode;

@Service
public class OrganizationService {

    private final OrganizationRepository organizationRepository;

    public OrganizationService(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    @Transactional
    public OrganizationResponse createOrganization(CreateOrganizationRequest request) {
        String upperCode = request.code().toUpperCase();
        if (organizationRepository.existsByCode(upperCode)) {
            throw new OrganizationAlreadyExistsException(upperCode);
        }

        OffsetDateTime now = OffsetDateTime.now();
        Organization organization = new Organization(
                null,
                upperCode,
                request.name(),
                request.legalName(),
                request.baseCurrency() != null ? request.baseCurrency() : CurrencyCode.INR.code(),
                request.timezone() != null ? request.timezone() : "Asia/Kolkata",
                true,
                now,
                now
        );

        Organization saved = organizationRepository.save(organization);
        return mapToResponse(saved);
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
                OffsetDateTime.now()
        );

        Organization saved = organizationRepository.save(updated);
        return mapToResponse(saved);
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
                org.getUpdatedAt()
        );
    }
}