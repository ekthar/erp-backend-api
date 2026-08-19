package com.ruledbooks.erp.shared.infrastructure.security;

import com.ruledbooks.erp.auth.domain.repository.PermissionRepository;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Set;

@Service
public class UserPermissionCacheService {

    private static final Duration CACHE_TTL = Duration.ofHours(8);

    private final RedisTemplate<String, String> redisTemplate;
    private final PermissionRepository permissionRepository;

    public UserPermissionCacheService(RedisTemplate<String, String> redisTemplate,
                                      PermissionRepository permissionRepository) {
        this.redisTemplate = redisTemplate;
        this.permissionRepository = permissionRepository;
    }

    /**
     * Builds a tenant-scoped Redis key to prevent ID collision across cloud and local users.
     * Pattern: org:{orgId}:user:{userId}:permissions
     */
    private String buildCacheKey(Long orgId, Long userId) {
        return String.format("org:%d:user:%d:permissions", orgId, userId);
    }

    /**
     * Gets user permissions from Redis cache scoped by orgId and userId.
     */
    public List<String> getUserPermissions(Long orgId, Long userId) {
        String cacheKey = buildCacheKey(orgId, userId);
        System.out.println("cacheKey:"+cacheKey);
        // 1. Fetch from Redis Set
        Set<String> cachedPermissions = redisTemplate.opsForSet().members(cacheKey);
        System.out.println("cachedPermissions:"+cachedPermissions);

        if (cachedPermissions != null && !cachedPermissions.isEmpty()) {
            return List.copyOf(cachedPermissions);
        }

        // 2. Cache Miss: Fetch from DB using tenant context
        List<String> permissionsFromDb = permissionRepository.findPermissionCodesByOrgIdAndUserId(orgId, userId);
        System.out.println("permissionsFromDb:"+permissionsFromDb);

        if (!permissionsFromDb.isEmpty()) {
            // 3. Hydrate Redis Set and set TTL
            redisTemplate.opsForSet().add(cacheKey, permissionsFromDb.toArray(new String[0]));
            redisTemplate.expire(cacheKey, CACHE_TTL);
        }
        System.out.println("returning permission from db:");

        return permissionsFromDb;
    }

    /**
     * Evicts the tenant-scoped user permissions cache when role/permissions change.
     */
    public void evictUserPermissions(Long orgId, Long userId) {
        redisTemplate.delete(buildCacheKey(orgId, userId));
    }
}