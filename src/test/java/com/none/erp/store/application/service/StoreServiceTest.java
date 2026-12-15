package com.none.erp.store.application.service;

import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.store.application.dto.StoreDto.CreateStoreRequest;
import com.none.erp.store.application.dto.StoreDto.UpdateStoreRequest;
import com.none.erp.store.domain.model.Store;
import com.none.erp.store.domain.repository.StoreRepository;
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
class StoreServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    @Mock
    StoreRepository storeRepository;

    @Mock
    com.none.erp.licensing.contract.LicensingContract licensingContract;

    @InjectMocks
    StoreService service;

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    @Test
    void createStoreUpperCasesCodeScopesOrgAndSetsAuditUsers() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(storeRepository.existsByCodeAndOrganizationId("MAIN", ORG_ID)).thenReturn(false);
        when(storeRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var response = service.createStore(null,
                new CreateStoreRequest("main", "Main Store", "GST", "+100", "s@t.local", null, null));

        ArgumentCaptor<Store> captor = ArgumentCaptor.forClass(Store.class);
        verify(storeRepository).save(captor.capture());
        Store saved = captor.getValue();
        assertThat(saved.getCode()).isEqualTo("MAIN");
        assertThat(saved.getOrganizationId()).isEqualTo(ORG_ID);
        assertThat(saved.getCreatedBy()).isEqualTo(USER_ID);
        assertThat(saved.getUpdatedBy()).isEqualTo(USER_ID);
        assertThat(response.code()).isEqualTo("MAIN");
        verify(storeRepository).existsByCodeAndOrganizationId("MAIN", ORG_ID);
    }

    @Test
    void createStoreEnforcesThePlanQuotaBeforeSaving() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(storeRepository.countByOrganizationId(ORG_ID)).thenReturn(3L);
        org.mockito.Mockito.doThrow(
                        new com.none.erp.licensing.domain.exception.LicensingExceptions.QuotaExceeded("plan allows at most 3"))
                .when(licensingContract).assertWithinQuota(ORG_ID, "MAX_STORES", 3L);

        assertThatThrownBy(() -> service.createStore(null,
                new CreateStoreRequest("extra", "Extra Store", null, null, null, null, null)))
                .isInstanceOf(com.none.erp.licensing.domain.exception.LicensingExceptions.QuotaExceeded.class);
        verify(storeRepository, never()).save(any());
    }

    @Test
    void createStoreRejectsDuplicateCodeAndNeverSaves() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(storeRepository.existsByCodeAndOrganizationId("MAIN", ORG_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.createStore(null,
                new CreateStoreRequest("main", "Main Store", "GST", "+100", "s@t.local", null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");
        verify(storeRepository, never()).save(any());
    }

    @Test
    void getStoreByIdReturnsMappedResponseScopedToOrganization() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(storeRepository.findByIdAndOrganizationId(5L, ORG_ID))
                .thenReturn(Optional.of(DomainFixtures.store(5L, ORG_ID)));

        var response = service.getStoreById(5L);

        assertThat(response.id()).isEqualTo(5L);
        verify(storeRepository).findByIdAndOrganizationId(5L, ORG_ID);
    }

    @Test
    void getStoreByIdThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(storeRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getStoreById(5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Store not found");
    }

    @Test
    void getAllStoresUsesOffsetAndOrgScope() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        var pageResult = new ResponseDto.PageResult<>(List.of(DomainFixtures.store(1L, ORG_ID)), 1L);
        when(storeRepository.findAllByOrganizationId(ORG_ID, "ma", null, 10, 20)).thenReturn(pageResult);

        PageResponse<?> page = service.getAllStores("ma", 2, 10);

        assertThat(page.totalElements()).isEqualTo(1L);
        verify(storeRepository).findAllByOrganizationId(ORG_ID, "ma", null, 10, 20);
    }

    @Test
    void updateStoreThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(storeRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateStore(5L,
                new UpdateStoreRequest("New", "GST", "+200", "n@t.local", null, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Store not found");
        verify(storeRepository, never()).save(any());
    }

    @Test
    void updateStorePreservesCodeAndCreatedAt() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Store existing = DomainFixtures.store(5L, ORG_ID, "MAIN", "Main");
        when(storeRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(storeRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        service.updateStore(5L, new UpdateStoreRequest("New", "GST", "+200", "n@t.local", null, true));

        ArgumentCaptor<Store> captor = ArgumentCaptor.forClass(Store.class);
        verify(storeRepository).save(captor.capture());
        Store saved = captor.getValue();
        assertThat(saved.getCode()).isEqualTo("MAIN");
        assertThat(saved.getCreatedAt()).isEqualTo(existing.getCreatedAt());
        assertThat(saved.getName()).isEqualTo("New");
    }

    @Test
    void updateStoreFallsBackToExistingActiveWhenNull() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Store existing = DomainFixtures.store(5L, ORG_ID);
        when(storeRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(storeRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var response = service.updateStore(5L,
                new UpdateStoreRequest("New", "GST", "+200", "n@t.local", null, null));

        assertThat(response.isActive()).isEqualTo(existing.isActive());
    }

    @Test
    void deactivateStoreThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(storeRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deactivateStore(5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Store not found");
        verify(storeRepository, never()).save(any());
    }

    @Test
    void deactivateStoreSetsActiveFalseWhilePreservingOtherFields() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Store existing = DomainFixtures.store(5L, ORG_ID, "MAIN", "Main");
        when(storeRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(storeRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        service.deactivateStore(5L);

        ArgumentCaptor<Store> captor = ArgumentCaptor.forClass(Store.class);
        verify(storeRepository).save(captor.capture());
        Store saved = captor.getValue();
        assertThat(saved.isActive()).isFalse();
        assertThat(saved.getCode()).isEqualTo("MAIN");
        assertThat(saved.getName()).isEqualTo("Main");
    }

    // ---------------------------------------------------- business unit (V567, additive)

    @Test
    void createStoreCarriesOptionalBusinessUnitId() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(storeRepository.existsByCodeAndOrganizationId("MAIN", ORG_ID)).thenReturn(false);
        when(storeRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        service.createStore(null, new CreateStoreRequest(
                "main", "Main Store", "GST", "+100", "s@t.local", null, 11L));

        ArgumentCaptor<Store> captor = ArgumentCaptor.forClass(Store.class);
        verify(storeRepository).save(captor.capture());
        assertThat(captor.getValue().getBusinessUnitId()).isEqualTo(11L);
    }

    @Test
    void assignBusinessUnitWritesAssignmentThroughDedicatedPortMethod() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Store assigned = new Store(5L, ORG_ID, "STORE-5", "Store 5", null,
                "+1000000000", "store@test.local", null, 11L, true,
                java.time.OffsetDateTime.now(), java.time.OffsetDateTime.now(), 1L, null);
        when(storeRepository.findByIdAndOrganizationId(5L, ORG_ID))
                .thenReturn(Optional.of(DomainFixtures.store(5L, ORG_ID)))
                .thenReturn(Optional.of(assigned));
        when(storeRepository.assignBusinessUnit(5L, ORG_ID, 11L, USER_ID)).thenReturn(true);

        var response = service.assignBusinessUnit(5L, 11L);

        assertThat(response.businessUnitId()).isEqualTo(11L);
        verify(storeRepository).assignBusinessUnit(5L, ORG_ID, 11L, USER_ID);
    }

    @Test
    void assignBusinessUnitWithNullUnassignsTheStore() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(storeRepository.findByIdAndOrganizationId(5L, ORG_ID))
                .thenReturn(Optional.of(DomainFixtures.store(5L, ORG_ID)))
                .thenReturn(Optional.of(DomainFixtures.store(5L, ORG_ID)));
        when(storeRepository.assignBusinessUnit(5L, ORG_ID, null, USER_ID)).thenReturn(true);

        var response = service.assignBusinessUnit(5L, null);

        assertThat(response.businessUnitId()).isNull();
        verify(storeRepository).assignBusinessUnit(5L, ORG_ID, null, USER_ID);
    }

    @Test
    void assignBusinessUnitThrowsWhenStoreNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(storeRepository.findByIdAndOrganizationId(99L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.assignBusinessUnit(99L, 11L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Store not found");
        verify(storeRepository, never()).assignBusinessUnit(any(), any(), any(), any());
    }

    @Test
    void getAllStoresPassesBusinessUnitFilterToTheRepository() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        var pageResult = new ResponseDto.PageResult<>(List.of(DomainFixtures.store(1L, ORG_ID)), 1L);
        when(storeRepository.findAllByOrganizationId(ORG_ID, null, 11L, 20, 0)).thenReturn(pageResult);

        PageResponse<?> page = service.getAllStores(null, 11L, 0, 20);

        assertThat(page.totalElements()).isEqualTo(1L);
        verify(storeRepository).findAllByOrganizationId(ORG_ID, null, 11L, 20, 0);
    }
}
