package com.jvjhs.erp.shared.infrastructure.security;

import com.jvjhs.erp.shared.infrastructure.constant.SecurityConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurrentUserContextTest {

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void regularUserCannotWriteToAnotherOrganization() {
        CurrentUserContext.set(7L, 42L, List.of("CASHIER"));

        assertThat(CurrentUserContext.getEffectiveOrganizationId()).isEqualTo(42L);
        assertThat(CurrentUserContext.resolveWriteOrganizationId(99L)).isEqualTo(42L);
    }

    @Test
    void superadminMaySelectExplicitTargetOrganizationForWrites() {
        CurrentUserContext.set(1L, 42L, List.of(SecurityConstants.ROLE_SUPER_ADMIN));

        assertThat(CurrentUserContext.isSuperAdmin()).isTrue();
        assertThat(CurrentUserContext.getEffectiveOrganizationId()).isNull();
        assertThat(CurrentUserContext.resolveWriteOrganizationId(99L)).isEqualTo(99L);
    }

    @Test
    void superadminWriteRequiresTargetOrganization() {
        CurrentUserContext.set(1L, 42L, List.of(SecurityConstants.ROLE_SUPER_ADMIN));

        assertThatThrownBy(() -> CurrentUserContext.resolveWriteOrganizationId(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Target organization ID");
    }

    @Test
    void clearRemovesAllContextValues() {
        CurrentUserContext.set(7L, 42L, List.of("CASHIER"));

        CurrentUserContext.clear();

        assertThat(CurrentUserContext.getCurrentUserId()).isEmpty();
        assertThat(CurrentUserContext.getCurrentOrganizationId()).isEmpty();
        assertThat(CurrentUserContext.isSuperAdmin()).isFalse();
    }
}
