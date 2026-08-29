package com.none.erp.register.application.service;

import com.none.erp.register.application.dto.RegisterDto.CreateRegisterRequest;
import com.none.erp.register.application.dto.RegisterDto.UpdateRegisterRequest;
import com.none.erp.register.domain.model.Register;
import com.none.erp.register.domain.repository.RegisterRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.infrastructure.security.DataScopeEvaluator;
import com.none.erp.shared.infrastructure.security.SecurityUtils;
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
class RegisterServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;
    private static final Long STORE_ID = 3L;

    @Mock
    RegisterRepository registerRepository;

    @Mock
    StoreRepository storeRepository;

    @Mock
    SecurityUtils securityUtils;

    @InjectMocks
    RegisterService service;

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    @Test
    void createRegisterUpperCasesCodeAndScopesStoreToOrganization() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(storeRepository.findByIdAndOrganizationId(STORE_ID, ORG_ID))
                .thenReturn(Optional.of(DomainFixtures.store(STORE_ID, ORG_ID)));
        when(registerRepository.existsByCodeAndStoreId("REG1", STORE_ID)).thenReturn(false);
        when(registerRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var response = service.createRegister(null,
                new CreateRegisterRequest(STORE_ID, "reg1", "Register 1", null, null, null, null));

        ArgumentCaptor<Register> captor = ArgumentCaptor.forClass(Register.class);
        verify(registerRepository).save(captor.capture());
        Register saved = captor.getValue();
        assertThat(saved.getCode()).isEqualTo("REG1");
        assertThat(saved.getOrganizationId()).isEqualTo(ORG_ID);
        assertThat(saved.getCreatedBy()).isEqualTo(USER_ID);
        assertThat(response.code()).isEqualTo("REG1");
    }

    @Test
    void createRegisterThrowsWhenStoreNotInOrganization() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(storeRepository.findByIdAndOrganizationId(STORE_ID, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createRegister(null,
                new CreateRegisterRequest(STORE_ID, "reg1", "Register 1", null, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid store or access denied");
        verify(registerRepository, never()).save(any());
    }

    @Test
    void createRegisterRejectsDuplicateCodeAndNeverSaves() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(storeRepository.findByIdAndOrganizationId(STORE_ID, ORG_ID))
                .thenReturn(Optional.of(DomainFixtures.store(STORE_ID, ORG_ID)));
        when(registerRepository.existsByCodeAndStoreId("REG1", STORE_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.createRegister(null,
                new CreateRegisterRequest(STORE_ID, "reg1", "Register 1", null, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");
        verify(registerRepository, never()).save(any());
    }

    @Test
    void getRegisterByIdScopesByStoreAndOrganization() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(registerRepository.findByIdAndStoreIdOrgId(5L, STORE_ID, ORG_ID))
                .thenReturn(Optional.of(DomainFixtures.register(5L, ORG_ID, STORE_ID)));

        var response = service.getRegisterById(5L, STORE_ID);

        assertThat(response.id()).isEqualTo(5L);
        verify(registerRepository).findByIdAndStoreIdOrgId(5L, STORE_ID, ORG_ID);
    }

    @Test
    void getRegisterByIdThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(registerRepository.findByIdAndStoreIdOrgId(5L, STORE_ID, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getRegisterById(5L, STORE_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid store or access denied");
    }

    @Test
    void getAllRegistersValidatesStoreThenResolvesScopeAndOffset() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(storeRepository.findByIdAndOrganizationId(STORE_ID, ORG_ID))
                .thenReturn(Optional.of(DomainFixtures.store(STORE_ID, ORG_ID)));
        when(securityUtils.resolveDataScopeForPermission("registers:read"))
                .thenReturn(DataScopeEvaluator.ScopeType.ORGANIZATION);
        var pageResult = new ResponseDto.PageResult<>(List.of(DomainFixtures.register(1L, ORG_ID, STORE_ID)), 1L);
        when(registerRepository.findAllByStoreId(ORG_ID, STORE_ID, "re", 10, 20, DataScopeEvaluator.ScopeType.ORGANIZATION))
                .thenReturn(pageResult);

        PageResponse<?> page = service.getAllRegisters(STORE_ID, "re", 2, 10);

        assertThat(page.totalElements()).isEqualTo(1L);
        verify(registerRepository).findAllByStoreId(ORG_ID, STORE_ID, "re", 10, 20, DataScopeEvaluator.ScopeType.ORGANIZATION);
    }

    @Test
    void getAllRegistersThrowsWhenStoreNotInOrganization() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(storeRepository.findByIdAndOrganizationId(STORE_ID, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getAllRegisters(STORE_ID, "re", 0, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid store or access denied");
    }

    @Test
    void updateRegisterThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(registerRepository.findByIdAndStoreIdOrgId(5L, STORE_ID, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateRegister(5L, STORE_ID,
                new UpdateRegisterRequest("New", null, null, null, null, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid store or access denied");
        verify(registerRepository, never()).save(any());
    }

    @Test
    void updateRegisterPreservesCodeCreatedByAndCreatedAt() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Register existing = DomainFixtures.register(5L, ORG_ID, STORE_ID, "REG5", "Register 5");
        when(registerRepository.findByIdAndStoreIdOrgId(5L, STORE_ID, ORG_ID)).thenReturn(Optional.of(existing));
        when(registerRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        service.updateRegister(5L, STORE_ID, new UpdateRegisterRequest("New", null, null, null, null, true));

        ArgumentCaptor<Register> captor = ArgumentCaptor.forClass(Register.class);
        verify(registerRepository).save(captor.capture());
        Register saved = captor.getValue();
        assertThat(saved.getCode()).isEqualTo("REG5");
        assertThat(saved.getCreatedBy()).isEqualTo(existing.getCreatedBy());
        assertThat(saved.getCreatedAt()).isEqualTo(existing.getCreatedAt());
        assertThat(saved.getName()).isEqualTo("New");
    }

    @Test
    void updateRegisterFallsBackToExistingActiveWhenNull() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Register existing = DomainFixtures.register(5L, ORG_ID, STORE_ID);
        when(registerRepository.findByIdAndStoreIdOrgId(5L, STORE_ID, ORG_ID)).thenReturn(Optional.of(existing));
        when(registerRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var response = service.updateRegister(5L, STORE_ID,
                new UpdateRegisterRequest("New", null, null, null, null, null));

        assertThat(response.isActive()).isEqualTo(existing.isActive());
    }

    @Test
    void deleteRegisterThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(registerRepository.findByIdAndStoreIdOrgId(5L, STORE_ID, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteRegister(5L, STORE_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid store or access denied");
        verify(registerRepository, never()).deleteByIdAndStoreId(any(), any());
    }

    @Test
    void deleteRegisterThrowsWhenDeleteReturnsFalse() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(registerRepository.findByIdAndStoreIdOrgId(5L, STORE_ID, ORG_ID))
                .thenReturn(Optional.of(DomainFixtures.register(5L, ORG_ID, STORE_ID)));
        when(registerRepository.deleteByIdAndStoreId(5L, STORE_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.deleteRegister(5L, STORE_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Register not found");
    }

    @Test
    void deleteRegisterSucceedsWhenDeleteReturnsTrue() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(registerRepository.findByIdAndStoreIdOrgId(5L, STORE_ID, ORG_ID))
                .thenReturn(Optional.of(DomainFixtures.register(5L, ORG_ID, STORE_ID)));
        when(registerRepository.deleteByIdAndStoreId(5L, STORE_ID)).thenReturn(true);

        service.deleteRegister(5L, STORE_ID);

        verify(registerRepository).deleteByIdAndStoreId(5L, STORE_ID);
    }
}
