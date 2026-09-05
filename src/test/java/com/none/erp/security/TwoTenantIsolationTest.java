package com.none.erp.security;

import com.none.erp.address.application.dto.AddressDto.UpdateAddressRequest;
import com.none.erp.address.application.service.AddressService;
import com.none.erp.address.domain.repository.AddressRepository;
import com.none.erp.employee.application.dto.EmployeeDto.UpdateEmployeeRequest;
import com.none.erp.employee.application.service.EmployeeService;
import com.none.erp.employee.domain.repository.EmployeeRepository;
import com.none.erp.register.application.dto.RegisterDto.UpdateRegisterRequest;
import com.none.erp.register.application.service.RegisterService;
import com.none.erp.register.domain.repository.RegisterRepository;
import com.none.erp.shared.infrastructure.security.SecurityUtils;
import com.none.erp.store.application.dto.StoreDto.UpdateStoreRequest;
import com.none.erp.store.application.service.StoreService;
import com.none.erp.store.domain.repository.StoreRepository;
import com.none.erp.support.CurrentUserContextSupport;
import com.none.erp.support.DomainFixtures;
import com.none.erp.user.application.dto.UserDto.UpdateUserRequest;
import com.none.erp.user.application.service.UserService;
import com.none.erp.user.domain.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Proves cross-tenant reads and writes are impossible at the service layer.
 *
 * <p>The scenario is always the same: the caller belongs to tenant A (org 1), but the
 * requested id is owned by tenant B (org 2). Repositories are stubbed so the record is
 * only resolvable under tenant B's scope; under the caller's own scope the lookup returns
 * empty. Each test asserts a not-found error AND captures the organization (or store)
 * argument the service passed into the repository, proving the service always carries the
 * caller's own tenant into the predicate and never the foreign tenant's. Write paths
 * additionally assert the not-found short-circuits before any persistence call.
 */
@ExtendWith(MockitoExtension.class)
class TwoTenantIsolationTest {

    private static final Long CALLER_USER_ID = 7L;
    private static final Long TENANT_A_ORG = 1L;
    private static final Long TENANT_B_ORG = 2L;
    private static final Long TENANT_A_STORE = 10L;
    private static final Long TENANT_B_STORE = 20L;
    private static final Long FOREIGN_ID = 99L;

    @AfterEach
    void clearContext() {
        CurrentUserContextSupport.clear();
    }

    // ---------------------------------------------------------------------
    // Employee
    // ---------------------------------------------------------------------

    @Nested
    class EmployeeIsolation {

        @Mock
        EmployeeRepository employeeRepository;

        @AfterEach
        void clear() {
            CurrentUserContextSupport.clear();
        }

        @Test
        void readerFromTenantACannotSeeTenantBEmployee() {
            CurrentUserContextSupport.asUser(CALLER_USER_ID, TENANT_A_ORG);
            EmployeeService service = new EmployeeService(employeeRepository);
            // The record only exists under tenant B's scope.
            lenient().when(employeeRepository.findByIdAndOrganizationId(FOREIGN_ID, TENANT_B_ORG))
                    .thenReturn(Optional.of(DomainFixtures.employee(FOREIGN_ID, TENANT_B_ORG)));
            when(employeeRepository.findByIdAndOrganizationId(FOREIGN_ID, TENANT_A_ORG))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getEmployeeById(FOREIGN_ID))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Employee not found");

            ArgumentCaptor<Long> orgCaptor = ArgumentCaptor.forClass(Long.class);
            verify(employeeRepository).findByIdAndOrganizationId(eq(FOREIGN_ID), orgCaptor.capture());
            assertThat(orgCaptor.getValue()).isEqualTo(TENANT_A_ORG);
        }

        @Test
        void updaterFromTenantACannotWriteTenantBEmployeeAndNeverSaves() {
            CurrentUserContextSupport.asUser(CALLER_USER_ID, TENANT_A_ORG);
            EmployeeService service = new EmployeeService(employeeRepository);
            when(employeeRepository.findByIdAndOrganizationId(FOREIGN_ID, TENANT_A_ORG))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateEmployee(FOREIGN_ID,
                    new UpdateEmployeeRequest("Hijack", "+200", "Manager", true)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Employee not found");

            verify(employeeRepository).findByIdAndOrganizationId(FOREIGN_ID, TENANT_A_ORG);
            verify(employeeRepository, never()).save(any());
        }

        @Test
        void deleterFromTenantAScopesDeleteToCallerOrganization() {
            CurrentUserContextSupport.asUser(CALLER_USER_ID, TENANT_A_ORG);
            EmployeeService service = new EmployeeService(employeeRepository);
            when(employeeRepository.deleteByIdAndOrganizationId(FOREIGN_ID, TENANT_A_ORG)).thenReturn(false);

            assertThatThrownBy(() -> service.deleteEmployee(FOREIGN_ID))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Employee not found");

            ArgumentCaptor<Long> orgCaptor = ArgumentCaptor.forClass(Long.class);
            verify(employeeRepository).deleteByIdAndOrganizationId(eq(FOREIGN_ID), orgCaptor.capture());
            assertThat(orgCaptor.getValue()).isEqualTo(TENANT_A_ORG);
        }
    }

    // ---------------------------------------------------------------------
    // Store
    // ---------------------------------------------------------------------

    @Nested
    class StoreIsolation {

        @Mock
        StoreRepository storeRepository;

        @AfterEach
        void clear() {
            CurrentUserContextSupport.clear();
        }

        @Test
        void readerFromTenantACannotSeeTenantBStore() {
            CurrentUserContextSupport.asUser(CALLER_USER_ID, TENANT_A_ORG);
            StoreService service = new StoreService(storeRepository, org.mockito.Mockito.mock(com.none.erp.licensing.contract.LicensingContract.class));
            lenient().when(storeRepository.findByIdAndOrganizationId(FOREIGN_ID, TENANT_B_ORG))
                    .thenReturn(Optional.of(DomainFixtures.store(FOREIGN_ID, TENANT_B_ORG)));
            when(storeRepository.findByIdAndOrganizationId(FOREIGN_ID, TENANT_A_ORG))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getStoreById(FOREIGN_ID))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Store not found");

            ArgumentCaptor<Long> orgCaptor = ArgumentCaptor.forClass(Long.class);
            verify(storeRepository).findByIdAndOrganizationId(eq(FOREIGN_ID), orgCaptor.capture());
            assertThat(orgCaptor.getValue()).isEqualTo(TENANT_A_ORG);
        }

        @Test
        void updaterFromTenantACannotWriteTenantBStoreAndNeverSaves() {
            CurrentUserContextSupport.asUser(CALLER_USER_ID, TENANT_A_ORG);
            StoreService service = new StoreService(storeRepository, org.mockito.Mockito.mock(com.none.erp.licensing.contract.LicensingContract.class));
            when(storeRepository.findByIdAndOrganizationId(FOREIGN_ID, TENANT_A_ORG))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateStore(FOREIGN_ID,
                    new UpdateStoreRequest("Hijack", "GST", "+200", "n@t.local", null, true)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Store not found");

            verify(storeRepository).findByIdAndOrganizationId(FOREIGN_ID, TENANT_A_ORG);
            verify(storeRepository, never()).save(any());
        }

        @Test
        void deactivatorFromTenantACannotTouchTenantBStoreAndNeverSaves() {
            CurrentUserContextSupport.asUser(CALLER_USER_ID, TENANT_A_ORG);
            StoreService service = new StoreService(storeRepository, org.mockito.Mockito.mock(com.none.erp.licensing.contract.LicensingContract.class));
            when(storeRepository.findByIdAndOrganizationId(FOREIGN_ID, TENANT_A_ORG))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.deactivateStore(FOREIGN_ID))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Store not found");

            ArgumentCaptor<Long> orgCaptor = ArgumentCaptor.forClass(Long.class);
            verify(storeRepository).findByIdAndOrganizationId(eq(FOREIGN_ID), orgCaptor.capture());
            assertThat(orgCaptor.getValue()).isEqualTo(TENANT_A_ORG);
            verify(storeRepository, never()).save(any());
        }
    }

    // ---------------------------------------------------------------------
    // User
    // ---------------------------------------------------------------------

    @Nested
    class UserIsolation {

        @Mock
        UserRepository userRepository;

        @Mock
        PasswordEncoder passwordEncoder;

        @Mock
        SecurityUtils securityUtils;

        @Mock
        com.none.erp.communication.application.service.EmailNotificationService emailNotificationService;

        @AfterEach
        void clear() {
            CurrentUserContextSupport.clear();
        }

        private UserService newService() {
            return new UserService(userRepository, passwordEncoder, securityUtils, emailNotificationService,
                    org.mockito.Mockito.mock(com.none.erp.licensing.contract.LicensingContract.class));
        }

        @Test
        void readerFromTenantACannotSeeTenantBUser() {
            CurrentUserContextSupport.asUser(CALLER_USER_ID, TENANT_A_ORG);
            UserService service = newService();
            lenient().when(userRepository.findByIdAndOrganizationId(FOREIGN_ID, TENANT_B_ORG))
                    .thenReturn(Optional.of(DomainFixtures.user(FOREIGN_ID, TENANT_B_ORG)));
            when(userRepository.findByIdAndOrganizationId(FOREIGN_ID, TENANT_A_ORG))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getUserById(FOREIGN_ID))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("User not found");

            ArgumentCaptor<Long> orgCaptor = ArgumentCaptor.forClass(Long.class);
            verify(userRepository).findByIdAndOrganizationId(eq(FOREIGN_ID), orgCaptor.capture());
            assertThat(orgCaptor.getValue()).isEqualTo(TENANT_A_ORG);
        }

        @Test
        void updaterFromTenantACannotWriteTenantBUserAndNeverSaves() {
            CurrentUserContextSupport.asUser(CALLER_USER_ID, TENANT_A_ORG);
            UserService service = newService();
            when(userRepository.findByIdAndOrganizationId(FOREIGN_ID, TENANT_A_ORG))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateUser(FOREIGN_ID,
                    new UpdateUserRequest("hijack@t.local", "+200", "Hijack", true)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("User not found");

            verify(userRepository).findByIdAndOrganizationId(FOREIGN_ID, TENANT_A_ORG);
            verify(userRepository, never()).save(any());
        }

        @Test
        void deleterFromTenantAScopesDeleteToCallerOrganization() {
            CurrentUserContextSupport.asUser(CALLER_USER_ID, TENANT_A_ORG);
            UserService service = newService();
            when(userRepository.deleteByIdAndOrganizationId(FOREIGN_ID, TENANT_A_ORG)).thenReturn(false);

            assertThatThrownBy(() -> service.deleteUser(FOREIGN_ID))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("User not found");

            ArgumentCaptor<Long> orgCaptor = ArgumentCaptor.forClass(Long.class);
            verify(userRepository).deleteByIdAndOrganizationId(eq(FOREIGN_ID), orgCaptor.capture());
            assertThat(orgCaptor.getValue()).isEqualTo(TENANT_A_ORG);
        }
    }

    // ---------------------------------------------------------------------
    // Address
    // ---------------------------------------------------------------------

    @Nested
    class AddressIsolation {

        @Mock
        AddressRepository addressRepository;

        @AfterEach
        void clear() {
            CurrentUserContextSupport.clear();
        }

        @Test
        void readerFromTenantACannotSeeTenantBAddress() {
            CurrentUserContextSupport.asUser(CALLER_USER_ID, TENANT_A_ORG);
            AddressService service = new AddressService(addressRepository);
            lenient().when(addressRepository.findById(FOREIGN_ID, TENANT_B_ORG))
                    .thenReturn(Optional.of(DomainFixtures.address(FOREIGN_ID, TENANT_B_ORG, null)));
            when(addressRepository.findById(FOREIGN_ID, TENANT_A_ORG)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getAddressById(FOREIGN_ID))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Address not found");

            ArgumentCaptor<Long> orgCaptor = ArgumentCaptor.forClass(Long.class);
            verify(addressRepository).findById(eq(FOREIGN_ID), orgCaptor.capture());
            assertThat(orgCaptor.getValue()).isEqualTo(TENANT_A_ORG);
        }

        @Test
        void updaterFromTenantACannotWriteTenantBAddressAndNeverSaves() {
            CurrentUserContextSupport.asUser(CALLER_USER_ID, TENANT_A_ORG);
            AddressService service = new AddressService(addressRepository);
            when(addressRepository.findById(FOREIGN_ID, TENANT_A_ORG)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateAddress(FOREIGN_ID,
                    new UpdateAddressRequest("2 Elm", "Gotham", "S", "C", "20002", true)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Address not found");

            verify(addressRepository).findById(FOREIGN_ID, TENANT_A_ORG);
            verify(addressRepository, never()).save(any());
        }

        @Test
        void deleterFromTenantACannotTouchTenantBAddressAndNeverDeletes() {
            CurrentUserContextSupport.asUser(CALLER_USER_ID, TENANT_A_ORG);
            AddressService service = new AddressService(addressRepository);
            // Single org-scoped delete: the affected-rows check replaces the findById pre-check.
            when(addressRepository.deleteByIdAndOrganizationId(FOREIGN_ID, TENANT_A_ORG)).thenReturn(false);

            assertThatThrownBy(() -> service.deleteAddress(FOREIGN_ID))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Address not found");

            ArgumentCaptor<Long> orgCaptor = ArgumentCaptor.forClass(Long.class);
            verify(addressRepository).deleteByIdAndOrganizationId(eq(FOREIGN_ID), orgCaptor.capture());
            assertThat(orgCaptor.getValue()).isEqualTo(TENANT_A_ORG);
            verify(addressRepository, never()).deleteById(any());
            verify(addressRepository, never()).save(any());
        }
    }

    // ---------------------------------------------------------------------
    // Register (store + org scoping)
    // ---------------------------------------------------------------------

    @Nested
    class RegisterIsolation {

        @Mock
        RegisterRepository registerRepository;

        @Mock
        StoreRepository storeRepository;

        @Mock
        SecurityUtils securityUtils;

        @AfterEach
        void clear() {
            CurrentUserContextSupport.clear();
        }

        private RegisterService newService() {
            return new RegisterService(registerRepository, storeRepository, securityUtils);
        }

        @Test
        void readerFromTenantACannotSeeRegisterOwnedByTenantBStoreAndOrg() {
            CurrentUserContextSupport.asUser(CALLER_USER_ID, TENANT_A_ORG);
            RegisterService service = newService();
            // Resolvable only under tenant B's store+org combination.
            lenient().when(registerRepository.findByIdAndStoreIdOrgId(FOREIGN_ID, TENANT_B_STORE, TENANT_B_ORG))
                    .thenReturn(Optional.of(DomainFixtures.register(FOREIGN_ID, TENANT_B_ORG, TENANT_B_STORE)));
            when(registerRepository.findByIdAndStoreIdOrgId(FOREIGN_ID, TENANT_A_STORE, TENANT_A_ORG))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getRegisterById(FOREIGN_ID, TENANT_A_STORE))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Invalid store or access denied");

            ArgumentCaptor<Long> storeCaptor = ArgumentCaptor.forClass(Long.class);
            ArgumentCaptor<Long> orgCaptor = ArgumentCaptor.forClass(Long.class);
            verify(registerRepository).findByIdAndStoreIdOrgId(eq(FOREIGN_ID), storeCaptor.capture(), orgCaptor.capture());
            assertThat(storeCaptor.getValue()).isEqualTo(TENANT_A_STORE);
            assertThat(orgCaptor.getValue()).isEqualTo(TENANT_A_ORG);
        }

        @Test
        void updaterFromTenantACannotWriteTenantBRegisterAndNeverSaves() {
            CurrentUserContextSupport.asUser(CALLER_USER_ID, TENANT_A_ORG);
            RegisterService service = newService();
            when(registerRepository.findByIdAndStoreIdOrgId(FOREIGN_ID, TENANT_A_STORE, TENANT_A_ORG))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateRegister(FOREIGN_ID, TENANT_A_STORE,
                    new UpdateRegisterRequest("Hijack", null, null, null, null, true)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Invalid store or access denied");

            verify(registerRepository).findByIdAndStoreIdOrgId(FOREIGN_ID, TENANT_A_STORE, TENANT_A_ORG);
            verify(registerRepository, never()).save(any());
        }

        @Test
        void deleterFromTenantACannotTouchTenantBRegisterAndNeverDeletes() {
            CurrentUserContextSupport.asUser(CALLER_USER_ID, TENANT_A_ORG);
            RegisterService service = newService();
            when(registerRepository.findByIdAndStoreIdOrgId(FOREIGN_ID, TENANT_A_STORE, TENANT_A_ORG))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.deleteRegister(FOREIGN_ID, TENANT_A_STORE))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Invalid store or access denied");

            ArgumentCaptor<Long> storeCaptor = ArgumentCaptor.forClass(Long.class);
            ArgumentCaptor<Long> orgCaptor = ArgumentCaptor.forClass(Long.class);
            verify(registerRepository).findByIdAndStoreIdOrgId(eq(FOREIGN_ID), storeCaptor.capture(), orgCaptor.capture());
            assertThat(storeCaptor.getValue()).isEqualTo(TENANT_A_STORE);
            assertThat(orgCaptor.getValue()).isEqualTo(TENANT_A_ORG);
            verify(registerRepository, never()).deleteByIdAndStoreId(any(), any());
        }
    }
}
