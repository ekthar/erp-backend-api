package com.none.erp.organization.businessunit.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.organization.businessunit.application.dto.BusinessUnitDto.BusinessUnitStatusRequest;
import com.none.erp.organization.businessunit.application.dto.BusinessUnitDto.BusinessUnitTreeNode;
import com.none.erp.organization.businessunit.application.dto.BusinessUnitDto.CreateBusinessUnitRequest;
import com.none.erp.organization.businessunit.application.dto.BusinessUnitDto.UpdateBusinessUnitRequest;
import com.none.erp.organization.businessunit.domain.exception.BusinessUnitExceptions;
import com.none.erp.organization.businessunit.domain.model.BusinessUnit;
import com.none.erp.organization.businessunit.domain.repository.BusinessUnitRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.support.CurrentUserContextSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BusinessUnitServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    @Mock
    BusinessUnitRepository businessUnitRepository;

    @Mock
    AuditLogWriter auditLogWriter;

    @Spy
    ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    BusinessUnitService service;

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    private static BusinessUnit unit(Long id, Long orgId, String code, Long parentId, boolean active) {
        return new BusinessUnit(id, orgId, code, "Unit " + code, parentId, active, 0L,
                USER_ID, USER_ID, OffsetDateTime.now(), OffsetDateTime.now());
    }

    // ------------------------------------------------------------------ create

    @Test
    void createUpperCasesCodeScopesOrgAndWritesAudit() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.existsByCodeAndOrganizationId("BRAND-A", ORG_ID)).thenReturn(false);
        when(businessUnitRepository.insert(any())).thenAnswer(i -> {
            BusinessUnit u = i.getArgument(0);
            return new BusinessUnit(11L, u.getOrganizationId(), u.getCode(), u.getName(), u.getParentId(),
                    u.isActive(), 0L, u.getCreatedBy(), u.getUpdatedBy(), OffsetDateTime.now(), OffsetDateTime.now());
        });

        var response = service.createBusinessUnit(null,
                new CreateBusinessUnitRequest("brand-a", "Brand A", null));

        assertThat(response.code()).isEqualTo("BRAND-A");
        assertThat(response.organizationId()).isEqualTo(ORG_ID);
        assertThat(response.isActive()).isTrue();
        verify(auditLogWriter).write(eq(ORG_ID), eq(USER_ID), eq("BUSINESS_UNIT"), eq(11L),
                eq("CREATE"), isNull(), any());
    }

    @Test
    void createRejectsDuplicateCodeAndNeverSaves() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.existsByCodeAndOrganizationId("BRAND-A", ORG_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.createBusinessUnit(null,
                new CreateBusinessUnitRequest("BRAND-A", "Brand A", null)))
                .isInstanceOf(BusinessUnitExceptions.InvalidState.class)
                .hasMessageContaining("already exists");
        verify(businessUnitRepository, never()).insert(any());
    }

    @Test
    void createRejectsParentThatIsAlreadyAChildUnit() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.findByIdAndOrganizationId(5L, ORG_ID))
                .thenReturn(Optional.of(unit(5L, ORG_ID, "CHILD", 9L, true)));

        assertThatThrownBy(() -> service.createBusinessUnit(null,
                new CreateBusinessUnitRequest("BRAND-A", "Brand A", 5L)))
                .isInstanceOf(BusinessUnitExceptions.InvalidState.class)
                .hasMessageContaining("one level");
        verify(businessUnitRepository, never()).insert(any());
    }

    @Test
    void createRejectsParentMissingInOrganization() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createBusinessUnit(null,
                new CreateBusinessUnitRequest("BRAND-A", "Brand A", 5L)))
                .isInstanceOf(BusinessUnitExceptions.NotFound.class);
        verify(businessUnitRepository, never()).insert(any());
    }

    @Test
    void createAcceptsRootParent() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.findByIdAndOrganizationId(5L, ORG_ID))
                .thenReturn(Optional.of(unit(5L, ORG_ID, "ROOT", null, true)));
        when(businessUnitRepository.insert(any())).thenAnswer(i -> {
            BusinessUnit u = i.getArgument(0);
            return new BusinessUnit(12L, u.getOrganizationId(), u.getCode(), u.getName(), u.getParentId(),
                    u.isActive(), 0L, u.getCreatedBy(), u.getUpdatedBy(), OffsetDateTime.now(), OffsetDateTime.now());
        });

        var response = service.createBusinessUnit(null,
                new CreateBusinessUnitRequest("NORTH", "North Franchise", 5L));

        assertThat(response.parentId()).isEqualTo(5L);
    }

    // ------------------------------------------------------------------ update

    @Test
    void updateRejectsSelfAsParent() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.findByIdAndOrganizationId(11L, ORG_ID))
                .thenReturn(Optional.of(unit(11L, ORG_ID, "BRAND-A", null, true)));

        assertThatThrownBy(() -> service.updateBusinessUnit(11L,
                new UpdateBusinessUnitRequest("Brand A", 11L, 0L)))
                .isInstanceOf(BusinessUnitExceptions.InvalidState.class)
                .hasMessageContaining("own parent");
    }

    @Test
    void updateRejectsUnitWithChildrenGainingAParent() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.findByIdAndOrganizationId(1L, ORG_ID))
                .thenReturn(Optional.of(unit(1L, ORG_ID, "ROOT", null, true)));
        when(businessUnitRepository.countChildUnits(1L)).thenReturn(2L);

        assertThatThrownBy(() -> service.updateBusinessUnit(1L,
                new UpdateBusinessUnitRequest("Root", 5L, 0L)))
                .isInstanceOf(BusinessUnitExceptions.InvalidState.class)
                .hasMessageContaining("child units");
        verify(businessUnitRepository, never()).updateDetails(any(), anyLong());
    }

    @Test
    void updateThrowsVersionConflictWhenExpectedVersionStale() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.findByIdAndOrganizationId(11L, ORG_ID))
                .thenReturn(Optional.of(unit(11L, ORG_ID, "BRAND-A", null, true)));
        when(businessUnitRepository.updateDetails(any(), eq(0L))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateBusinessUnit(11L,
                new UpdateBusinessUnitRequest("Renamed", null, 0L)))
                .isInstanceOf(BusinessUnitExceptions.VersionConflict.class);
    }

    @Test
    void updateWritesAuditAndReturnsSavedUnit() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.findByIdAndOrganizationId(11L, ORG_ID))
                .thenReturn(Optional.of(unit(11L, ORG_ID, "BRAND-A", null, true)));
        // validateParent looks up the requested parent (5L) in the same organization.
        when(businessUnitRepository.findByIdAndOrganizationId(5L, ORG_ID))
                .thenReturn(Optional.of(unit(5L, ORG_ID, "ROOT", null, true)));
        // The repository returns the persisted row, i.e. the updated name.
        when(businessUnitRepository.updateDetails(any(), eq(3L)))
                .thenReturn(Optional.of(new BusinessUnit(11L, ORG_ID, "BRAND-A", "Brand A renamed",
                        5L, true, 0L, USER_ID, USER_ID, java.time.OffsetDateTime.now(), java.time.OffsetDateTime.now())));

        var response = service.updateBusinessUnit(11L,
                new UpdateBusinessUnitRequest("Brand A renamed", 5L, 3L));

        assertThat(response.name()).contains("renamed");
        assertThat(response.parentId()).isEqualTo(5L);
        assertThat(response.version()).isEqualTo(0L);
        verify(auditLogWriter).write(eq(ORG_ID), eq(USER_ID), eq("BUSINESS_UNIT"), eq(11L),
                eq("UPDATE"), any(), any());
    }

    // ------------------------------------------------------------------ status

    @Test
    void deactivateRejectsWhenActiveStoresAreAssigned() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.findByIdAndOrganizationId(11L, ORG_ID))
                .thenReturn(Optional.of(unit(11L, ORG_ID, "BRAND-A", null, true)));
        when(businessUnitRepository.countActiveStores(11L)).thenReturn(2L);

        assertThatThrownBy(() -> service.deactivateBusinessUnit(11L, new BusinessUnitStatusRequest(0L)))
                .isInstanceOf(BusinessUnitExceptions.InvalidState.class)
                .hasMessageContaining("active store");
        verify(businessUnitRepository, never()).updateStatus(anyLong(), anyLong(), eq(false), any(), anyLong());
    }

    @Test
    void deactivateSucceedsWhenNoActiveStores() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.findByIdAndOrganizationId(11L, ORG_ID))
                .thenReturn(Optional.of(unit(11L, ORG_ID, "BRAND-A", null, true)));
        when(businessUnitRepository.countActiveStores(11L)).thenReturn(0L);
        when(businessUnitRepository.updateStatus(11L, ORG_ID, false, USER_ID, 0L))
                .thenReturn(Optional.of(unit(11L, ORG_ID, "BRAND-A", null, false)));

        var response = service.deactivateBusinessUnit(11L, new BusinessUnitStatusRequest(0L));

        assertThat(response.isActive()).isFalse();
        verify(auditLogWriter).write(eq(ORG_ID), eq(USER_ID), eq("BUSINESS_UNIT"), eq(11L),
                eq("DEACTIVATE"), any(), any());
    }

    @Test
    void activateThrowsVersionConflictWhenStale() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.findByIdAndOrganizationId(11L, ORG_ID))
                .thenReturn(Optional.of(unit(11L, ORG_ID, "BRAND-A", null, false)));
        when(businessUnitRepository.updateStatus(11L, ORG_ID, true, USER_ID, 9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.activateBusinessUnit(11L, new BusinessUnitStatusRequest(9L)))
                .isInstanceOf(BusinessUnitExceptions.VersionConflict.class);
    }

    // ------------------------------------------------------------------ delete

    @Test
    void deleteRejectsWhenEverReferencedByAnyStore() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.findByIdAndOrganizationId(11L, ORG_ID))
                .thenReturn(Optional.of(unit(11L, ORG_ID, "BRAND-A", null, false)));
        when(businessUnitRepository.countStoresReferencing(11L)).thenReturn(1L);

        assertThatThrownBy(() -> service.deleteBusinessUnit(11L))
                .isInstanceOf(BusinessUnitExceptions.InvalidState.class)
                .hasMessageContaining("referenced");
        verify(businessUnitRepository, never()).deleteByIdAndOrganizationId(anyLong(), anyLong());
    }

    @Test
    void deleteRejectsWhenChildUnitsExist() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.findByIdAndOrganizationId(1L, ORG_ID))
                .thenReturn(Optional.of(unit(1L, ORG_ID, "ROOT", null, true)));
        when(businessUnitRepository.countStoresReferencing(1L)).thenReturn(0L);
        when(businessUnitRepository.countChildUnits(1L)).thenReturn(3L);

        assertThatThrownBy(() -> service.deleteBusinessUnit(1L))
                .isInstanceOf(BusinessUnitExceptions.InvalidState.class)
                .hasMessageContaining("child business unit");
        verify(businessUnitRepository, never()).deleteByIdAndOrganizationId(anyLong(), anyLong());
    }

    @Test
    void deleteSucceedsWhenUnusedAndWritesAudit() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.findByIdAndOrganizationId(11L, ORG_ID))
                .thenReturn(Optional.of(unit(11L, ORG_ID, "BRAND-A", null, false)));
        when(businessUnitRepository.countStoresReferencing(11L)).thenReturn(0L);
        when(businessUnitRepository.countChildUnits(11L)).thenReturn(0L);
        when(businessUnitRepository.deleteByIdAndOrganizationId(11L, ORG_ID)).thenReturn(true);

        service.deleteBusinessUnit(11L);

        verify(auditLogWriter).write(eq(ORG_ID), eq(USER_ID), eq("BUSINESS_UNIT"), eq(11L),
                eq("DELETE"), any(), isNull());
    }

    // ------------------------------------------------------------------ tree

    @Test
    void treeNestsChildUnitsExactlyOneLevel() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        BusinessUnit rootA = unit(1L, ORG_ID, "ROOT-A", null, true);
        BusinessUnit childB = unit(2L, ORG_ID, "CHILD-B", 1L, true);
        BusinessUnit rootC = unit(3L, ORG_ID, "ROOT-C", null, false);
        when(businessUnitRepository.findAllByOrganizationId(ORG_ID))
                .thenReturn(List.of(rootA, childB, rootC));

        List<BusinessUnitTreeNode> tree = service.getBusinessUnitTree();

        assertThat(tree).hasSize(2);
        BusinessUnitTreeNode nodeA = tree.get(0);
        assertThat(nodeA.id()).isEqualTo(1L);
        assertThat(nodeA.children()).hasSize(1);
        assertThat(nodeA.children().get(0).id()).isEqualTo(2L);
        // Children are leaves: the one-level nesting invariant is visible in the payload.
        assertThat(nodeA.children().get(0).children()).isEmpty();
        assertThat(tree.get(1).id()).isEqualTo(3L);
        assertThat(tree.get(1).children()).isEmpty();
    }

    @Test
    void getBusinessUnitThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(businessUnitRepository.findByIdAndOrganizationId(99L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getBusinessUnit(99L))
                .isInstanceOf(BusinessUnitExceptions.NotFound.class);
    }
}
