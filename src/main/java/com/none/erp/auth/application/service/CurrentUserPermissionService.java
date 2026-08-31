package com.none.erp.auth.application.service;

import com.none.erp.auth.application.dto.CurrentUserAuthorizationResponse;
import com.none.erp.auth.domain.repository.PermissionRepository;
import com.none.erp.auth.domain.repository.UserRepository;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Builds the authorization payload for the currently authenticated user. Reads identity from
 * {@link CurrentUserContext} and returns roles + organization-scoped permission codes plus the
 * org/store context the UI uses for page and HTTP-call restriction. Single responsibility:
 * assembling the current user's authorization view.
 */
@Service
public class CurrentUserPermissionService {

    private final UserRepository userRepository;
    private final PermissionRepository permissionRepository;

    public CurrentUserPermissionService(UserRepository userRepository,
                                        PermissionRepository permissionRepository) {
        this.userRepository = userRepository;
        this.permissionRepository = permissionRepository;
    }

    /**
     * Returns the authorization payload for the current user. Permission lookups are
     * organization-scoped to the authenticated context.
     *
     * @throws IllegalStateException when no authenticated user/organization is present in context
     */
    @Transactional(readOnly = true)
    public CurrentUserAuthorizationResponse getCurrentUserAuthorization() {
        Long userId = CurrentUserContext.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("No authenticated user in context."));
        Long organizationId = CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(() -> new IllegalStateException("No organization in current user context."));
        Long activeStoreId = CurrentUserContext.getCurrentActiveStoreId().orElse(null);

        List<String> roles = userRepository.findRoleCodesByUserId(userId);
        List<String> permissions =
                permissionRepository.findPermissionCodesByOrgIdAndUserId(organizationId, userId);

        return new CurrentUserAuthorizationResponse(userId, organizationId, activeStoreId, roles, permissions);
    }

    /**
     * Returns just the current user's organization-scoped permission keys, for
     * UI page-level restriction checks that do not need the full payload.
     */
    @Transactional(readOnly = true)
    public List<String> getCurrentUserPermissionKeys() {
        return getCurrentUserAuthorization().permissions();
    }
}
