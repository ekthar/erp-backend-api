package com.ruledbooks.erp.shared.presentation.rest;

import com.ruledbooks.erp.shared.infrastructure.security.UserPermissionCacheService;
import com.ruledbooks.erp.store.application.service.StoreService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Health", description = "Endpoints for managing API health pings")
public class HealthController {

    private final UserPermissionCacheService permissionCacheService;

    public HealthController(UserPermissionCacheService permissionCacheService) {
        this.permissionCacheService = permissionCacheService;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        Long userId = 1L;
        Long orgId = 1L;
        permissionCacheService.evictUserPermissions(userId, orgId);

        return Map.of(
                "status", "UP",
                "service", "erp-backend"
        );
    }
}