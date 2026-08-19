package com.ruledbooks.erp.organization.application.service;

import com.ruledbooks.erp.organization.application.dto.OrganizationDto;
import com.ruledbooks.erp.organization.application.dto.OrganizationDto.*;
import com.ruledbooks.erp.organization.domain.exception.OrganizationAlreadyExistsException;
import com.ruledbooks.erp.organization.domain.exception.OrganizationNotFoundException;
import com.ruledbooks.erp.organization.domain.model.Organization;
import com.ruledbooks.erp.organization.domain.repository.OrganizationRepository;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.user.application.dto.UserDto;
import com.ruledbooks.erp.user.domain.model.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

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
                request.baseCurrency() != null ? request.baseCurrency() : "INR",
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
        return organizationRepository.findById(id)
                .map(this::mapToResponse)
                .orElseThrow(() -> new OrganizationNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<OrganizationResponse> getAllOrganizations(int page, int size) {
        int offset = page * size;
        long totalElements = organizationRepository.count();
        List<Organization> organizations = organizationRepository.findAll(size, offset);

//        return organizationRepository.findAll(size, offset).stream()
//                .map(this::mapToResponse)
//                .toList();

        List<OrganizationDto.OrganizationResponse> content = organizations.stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    @Transactional
    public OrganizationResponse updateOrganization(Long id, UpdateOrganizationRequest request) {
        Organization existing = organizationRepository.findById(id)
                .orElseThrow(() -> new OrganizationNotFoundException(id));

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