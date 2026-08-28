package com.none.erp.auth.application.dto;

import java.util.List;

/**
 * Authorization payload for the current user, consumed by the UI to decide which pages/menus
 * to render and which HTTP calls are permitted. All permission data is organization-scoped.
 */
public record CurrentUserAuthorizationResponse(
        Long userId,
        Long organizationId,
        Long activeStoreId,
        List<String> roles,
        List<String> permissions) {
}
