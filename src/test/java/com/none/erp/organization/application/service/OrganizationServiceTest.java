package com.none.erp.organization.application.service;

import com.none.erp.organization.application.dto.OrganizationDto.CreateOrganizationRequest;
import com.none.erp.organization.application.dto.OrganizationDto.OrganizationResponse;
import com.none.erp.organization.application.dto.OrganizationDto.UpdateOrganizationRequest;
import com.none.erp.organization.domain.exception.OrganizationAlreadyExistsException;
import com.none.erp.organization.domain.model.Organization;
import com.none.erp.organization.domain.repository.OrganizationRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.support.CurrentUserContextSupport;
import com.none.erp.support.DomainFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrganizationServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    @Mock
    OrganizationRepository organizationRepository;

    @InjectMocks
    OrganizationService service;

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    private CreateOrganizationRequest createRequest(String code, String name, String legalName,
                                                    String currency, String timezone) {
        return new CreateOrganizationRequest(code, name, legalName, currency, timezone);
    }

    @Test
    void createOrganizationUpperCasesCode() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(organizationRepository.existsByCode("ACME")).thenReturn(false);
        when(organizationRepository.save(any())).thenAnswer(i -> {
            Organization org = i.getArgument(0);
            return new Organization(100L, org.getCode(), org.getName(), org.getLegalName(),
                    org.getBaseCurrency(), org.getTimezone(), org.isActive(),
                    org.getCreatedAt(), org.getUpdatedAt());
        });

        OrganizationResponse response = service.createOrganization(
                createRequest("acme", "Acme", "Acme Ltd", "USD", "UTC"));

        ArgumentCaptor<Organization> captor = ArgumentCaptor.forClass(Organization.class);
        verify(organizationRepository).save(captor.capture());
        assertThat(captor.getValue().getCode()).isEqualTo("ACME");
        verify(organizationRepository).existsByCode("ACME");
        assertThat(response.code()).isEqualTo("ACME");
        assertThat(response.id()).isEqualTo(100L);
    }

    @Test
    void createOrganizationRejectsDuplicateCodeAndNeverSaves() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(organizationRepository.existsByCode("ACME")).thenReturn(true);

        assertThatThrownBy(() -> service.createOrganization(
                createRequest("acme", "Acme", "Acme Ltd", "USD", "UTC")))
                .isInstanceOf(OrganizationAlreadyExistsException.class);
        verify(organizationRepository, never()).save(any());
    }

    @Test
    void createOrganizationDefaultsCurrencyAndTimezoneWhenNull() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(organizationRepository.existsByCode("ACME")).thenReturn(false);
        when(organizationRepository.save(any())).thenAnswer(i -> {
            Organization org = i.getArgument(0);
            return new Organization(100L, org.getCode(), org.getName(), org.getLegalName(),
                    org.getBaseCurrency(), org.getTimezone(), org.isActive(),
                    org.getCreatedAt(), org.getUpdatedAt());
        });

        var response = service.createOrganization(
                createRequest("acme", "Acme", "Acme Ltd", null, null));

        assertThat(response.baseCurrency()).isEqualTo("INR");
        assertThat(response.timezone()).isEqualTo("Asia/Kolkata");
    }

    @Test
    void getOrganizationByIdReturnsMappedResponse() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(organizationRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(DomainFixtures.organization(5L, ORG_ID)));

        var response = service.getOrganizationById(5L);

        assertThat(response.id()).isEqualTo(5L);
    }

    @Test
    void getOrganizationByIdThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(organizationRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getOrganizationById(5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Organization not found");
    }

    @Test
    void getAllOrganizationsUsesEffectiveOrganizationAndOffset() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        var pageResult = new ResponseDto.PageResult<>(List.of(DomainFixtures.organization(1L, ORG_ID)), 1L);
        when(organizationRepository.findAll(ORG_ID, "ac", 10, 20)).thenReturn(pageResult);

        PageResponse<?> page = service.getAllOrganizations("ac", 2, 10);

        assertThat(page.totalElements()).isEqualTo(1L);
        verify(organizationRepository).findAll(ORG_ID, "ac", 10, 20);
    }

    @Test
    void updateOrganizationThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(organizationRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateOrganization(5L,
                new UpdateOrganizationRequest("New", "New Ltd", "EUR", "CET", true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Organization not found");
        verify(organizationRepository, never()).save(any());
    }

    @Test
    void updateOrganizationPreservesCodeAndCreatedAt() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Organization existing = DomainFixtures.organization(5L, "ACME", "Acme", ORG_ID);
        when(organizationRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(organizationRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        service.updateOrganization(5L, new UpdateOrganizationRequest("New", "New Ltd", "EUR", "CET", true));

        ArgumentCaptor<Organization> captor = ArgumentCaptor.forClass(Organization.class);
        verify(organizationRepository).save(captor.capture());
        Organization saved = captor.getValue();
        assertThat(saved.getCode()).isEqualTo("ACME");
        assertThat(saved.getCreatedAt()).isEqualTo(existing.getCreatedAt());
        assertThat(saved.getName()).isEqualTo("New");
    }

    @Test
    void updateOrganizationFallsBackToExistingValuesWhenNull() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Organization existing = DomainFixtures.organization(5L, "ACME", "Acme", ORG_ID);
        when(organizationRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(organizationRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var response = service.updateOrganization(5L,
                new UpdateOrganizationRequest("New", "New Ltd", null, null, null));

        assertThat(response.baseCurrency()).isEqualTo(existing.getBaseCurrency());
        assertThat(response.timezone()).isEqualTo(existing.getTimezone());
        assertThat(response.isActive()).isEqualTo(existing.isActive());
    }
}
