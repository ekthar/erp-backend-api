package com.jvjhs.erp.shared.infrastructure.security;

import com.jvjhs.erp.auth.domain.repository.PermissionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Set;

@Service
public class UserPermissionCacheService {

    private static final Logger LOGGER = LoggerFactory.getLogger(UserPermissionCacheService.class);
    private static final Duration CACHE_TTL = Duration.ofHours(8);

    private final RedisTemplate<String, String> redisTemplate;
    private final PermissionRepository permissionRepository;

    public UserPermissionCacheService(
            RedisTemplate<String, String> redisTemplate,
            PermissionRepository permissionRepository) {
        this.redisTemplate = redisTemplate;
        this.permissionRepository = permissionRepository;
    }

    public List<String> getUserPermissions(Long organizationId, Long userId) {
        if (organizationId == null || userId == null) {
            return List.of();
        }

        String cacheKey = buildCacheKey(organizationId, userId);
        Set<String> cachedPermissions = redisTemplate.opsForSet().members(cacheKey);
        if (cachedPermissions != null && !cachedPermissions.isEmpty()) {
            LOGGER.debug("Loaded {} permissions from cache for organization {} and user {}",
                    cachedPermissions.size(), organizationId, userId);
            return List.copyOf(cachedPermissions);
        }

        List<String> permissionsFromDatabase = permissionRepository
                .findPermissionCodesByOrgIdAndUserId(organizationId, userId);
        if (permissionsFromDatabase.isEmpty()) {
            return List.of();
        }

        redisTemplate.opsForSet().add(cacheKey, permissionsFromDatabase.toArray(new String[0]));
        redisTemplate.expire(cacheKey, CACHE_TTL);
        return List.copyOf(permissionsFromDatabase);
    }

    public void evictUserPermissions(Long organizationId, Long userId) {
        if (organizationId != null && userId != null) {
            redisTemplate.delete(buildCacheKey(organizationId, userId));
        }
    }

    private String buildCacheKey(Long organizationId, Long userId) {
        return String.format("org:%d:user:%d:permissions", organizationId, userId);
    }
}
