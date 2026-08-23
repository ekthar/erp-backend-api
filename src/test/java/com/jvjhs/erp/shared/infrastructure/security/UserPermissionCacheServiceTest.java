package com.jvjhs.erp.shared.infrastructure.security;

import com.jvjhs.erp.auth.domain.repository.PermissionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SetOperations;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserPermissionCacheServiceTest {

    @Mock
    private RedisTemplate<String, String> redisTemplate;

    @Mock
    private PermissionRepository permissionRepository;

    @Mock
    private SetOperations<String, String> setOperations;

    @Test
    void returnsCachedPermissionsWithoutDatabaseLookup() {
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.members("org:42:user:7:permissions"))
                .thenReturn(Set.of("sales:create", "sales:read"));

        UserPermissionCacheService service = new UserPermissionCacheService(redisTemplate, permissionRepository);

        assertThat(service.getUserPermissions(42L, 7L))
                .containsExactlyInAnyOrder("sales:create", "sales:read");
        verify(permissionRepository, never()).findPermissionCodesByOrgIdAndUserId(any(), any());
    }

    @Test
    void loadsDatabasePermissionsAndHydratesTenantScopedCache() {
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.members("org:42:user:7:permissions")).thenReturn(Set.of());
        when(permissionRepository.findPermissionCodesByOrgIdAndUserId(42L, 7L))
                .thenReturn(List.of("sales:create"));

        UserPermissionCacheService service = new UserPermissionCacheService(redisTemplate, permissionRepository);

        assertThat(service.getUserPermissions(42L, 7L)).containsExactly("sales:create");
        verify(setOperations).add("org:42:user:7:permissions", "sales:create");
        verify(redisTemplate).expire(eq("org:42:user:7:permissions"), any(Duration.class));
    }

    @Test
    void doesNotQueryOrCacheWhenIdentityClaimsAreIncomplete() {
        UserPermissionCacheService service = new UserPermissionCacheService(redisTemplate, permissionRepository);

        assertThat(service.getUserPermissions(null, 7L)).isEmpty();
        assertThat(service.getUserPermissions(42L, null)).isEmpty();
        verify(redisTemplate, never()).opsForSet();
        verify(permissionRepository, never()).findPermissionCodesByOrgIdAndUserId(any(), any());
    }
}
