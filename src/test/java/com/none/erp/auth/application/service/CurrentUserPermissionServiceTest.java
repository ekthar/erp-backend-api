package com.none.erp.auth.application.service;

import com.none.erp.auth.application.dto.CurrentUserAuthorizationResponse;
import com.none.erp.auth.domain.repository.PermissionRepository;
import com.none.erp.auth.domain.repository.UserRepository;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CurrentUserPermissionServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PermissionRepository permissionRepository;

    @InjectMocks
    private CurrentUserPermissionService service;

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void buildsPayloadFromContextWithOrgScopedPermissions() {
        CurrentUserContext.set(7L, 42L, List.of("MANAGER"), 99L);
        when(userRepository.findRoleCodesByUserId(7L)).thenReturn(List.of("MANAGER"));
        when(permissionRepository.findPermissionCodesByOrgIdAndUserId(42L, 7L))
                .thenReturn(List.of("sale:create", "auth:me"));

        CurrentUserAuthorizationResponse result = service.getCurrentUserAuthorization();

        assertThat(result.userId()).isEqualTo(7L);
        assertThat(result.organizationId()).isEqualTo(42L);
        assertThat(result.activeStoreId()).isEqualTo(99L);
        assertThat(result.roles()).containsExactly("MANAGER");
        assertThat(result.permissions()).containsExactly("sale:create", "auth:me");
        verify(permissionRepository).findPermissionCodesByOrgIdAndUserId(42L, 7L);
    }

    @Test
    void buildsPayloadWithNullActiveStoreWhenAbsent() {
        CurrentUserContext.set(7L, 42L, List.of("ADMIN"), null);
        when(userRepository.findRoleCodesByUserId(7L)).thenReturn(List.of("ADMIN"));
        when(permissionRepository.findPermissionCodesByOrgIdAndUserId(42L, 7L))
                .thenReturn(List.of("auth:me"));

        CurrentUserAuthorizationResponse result = service.getCurrentUserAuthorization();

        assertThat(result.activeStoreId()).isNull();
        assertThat(result.roles()).containsExactly("ADMIN");
        assertThat(result.permissions()).containsExactly("auth:me");
    }

    @Test
    void returnsOnlyPermissionKeysForTheUiEndpoint() {
        CurrentUserContext.set(7L, 42L, List.of("MANAGER"), 99L);
        when(userRepository.findRoleCodesByUserId(7L)).thenReturn(List.of("MANAGER"));
        when(permissionRepository.findPermissionCodesByOrgIdAndUserId(42L, 7L))
                .thenReturn(List.of("sale:create", "auth:me"));

        List<String> keys = service.getCurrentUserPermissionKeys();

        assertThat(keys).containsExactly("sale:create", "auth:me");
    }

    @Test
    void throwsWhenNoUserInContext() {
        // No CurrentUserContext.set(...) call.
        assertThatThrownBy(() -> service.getCurrentUserAuthorization())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No authenticated user");
    }

    @Test
    void throwsWhenNoOrganizationInContext() {
        CurrentUserContext.set(7L, null, List.of(), null);

        assertThatThrownBy(() -> service.getCurrentUserAuthorization())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No organization");
    }
}
