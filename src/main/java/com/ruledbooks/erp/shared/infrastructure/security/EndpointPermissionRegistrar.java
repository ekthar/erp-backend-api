package com.ruledbooks.erp.shared.infrastructure.security;

import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.Map;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Component
public class EndpointPermissionRegistrar implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(EndpointPermissionRegistrar.class);

    private final RequestMappingHandlerMapping handlerMapping;
    private final DSLContext dsl;
    private final UserPermissionCacheService userPermissionCacheService;
    @Value("${app.permissions.auto-sync.enabled:true}")
    private boolean autoSyncEnabled;

    public EndpointPermissionRegistrar(@Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping,
                                       DSLContext dsl, UserPermissionCacheService userPermissionCacheService) {
        this.handlerMapping = handlerMapping;
        this.dsl = dsl;
        this.userPermissionCacheService = userPermissionCacheService;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (!autoSyncEnabled) {
            log.info("Auto-sync of endpoint permissions is disabled via configuration.");
            return;
        }

        log.info("Starting automatic endpoint permission synchronization...");

        try {
            Map<RequestMappingInfo, HandlerMethod> endpoints = handlerMapping.getHandlerMethods();

            endpoints.forEach((info, method) -> {
                String controllerName = method.getBeanType().getSimpleName();
                Long superAdminRoleId = resolveSuperAdminRoleId();
                if (superAdminRoleId == null) {
                    return;
                }

                if (!controllerName.startsWith("org.springframework") && info.getDirectPaths() != null) {
                    info.getDirectPaths().forEach(path -> {
                        String permissionCode = formatPathToPermissionCode(path);
                        String module = extractModuleName(path);

                        if (permissionCode != null && !permissionCode.isBlank() && !permissionCode.startsWith(":")) {
                            // 1. Insert permission if missing
                            dsl.insertInto(table("permissions"))
                                    .set(field("code"), permissionCode)
                                    .set(field("module"), module)
                                    .set(field("description"), "Endpoint: " + info.getMethodsCondition() + " " + path)
                                    .onConflict(field("code"))
                                    .doNothing()
                                    .execute();

                            Integer permissionId = dsl.select(field("id", Integer.class))
                                    .from(table("permissions"))
                                    .where(field("code").eq(permissionCode))
                                    .fetchOneInto(Integer.class);

                            // 2. Grant the endpoint to the SUPERADMIN role by code, not by hard-coded id
                            dsl.insertInto(table("role_permissions"))
                                    .set(field("role_id"), superAdminRoleId)
                                    .set(field("permission_id"), permissionId)
                                    .onConflict(field("role_id"), field("permission_id"))
                                    .doNothing()
                                    .execute();
                        }
                    });
                }
            });

            log.info("Endpoint permission synchronization completed successfully.");
        } catch (Exception e) {
            log.error("Failed to auto-sync endpoint permissions on startup: {}", e.getMessage(), e);
            // Non-blocking: Do not crash app startup if sync fails in production
        }
    }

    private Long resolveSuperAdminRoleId() {
        return dsl.select(field("id", Long.class))
                .from(table("roles"))
                .where(field("code").eq("SUPERADMIN"))
                .fetchOne(field("id", Long.class));
    }

    private String formatPathToPermissionCode(String path) {
        String cleanPath = path.replaceFirst("^/api/v[0-9]+/", "").replaceAll("/\\{[^}]+\\}", "");
        String[] parts = cleanPath.split("/");

        if (parts.length >= 2) {
            return parts[0].toLowerCase() + ":" + parts[1].toLowerCase();
        } else if (parts.length == 1 && !parts[0].isBlank()) {
            return parts[0].toLowerCase() + ":access";
        }
        return null;
    }

    private String extractModuleName(String path) {
        String cleanPath = path.replaceFirst("^/api/v[0-9]+/", "");
        String[] parts = cleanPath.split("/");
        return parts.length > 0 ? parts[0].toUpperCase() : "GENERAL";
    }
}