package com.none.erp.pricing.application.service;

import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;

/**
 * Tenant/user context access for the pricing collaborators: the required organization id for
 * write paths, the effective (super-admin widened) organization id for reads, and the acting
 * user id for audit records.
 */
final class PricingContext {

    private PricingContext() {
    }

    static Long organizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    static Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    static Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }
}
