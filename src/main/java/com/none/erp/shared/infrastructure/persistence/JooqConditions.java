package com.none.erp.shared.infrastructure.persistence;

import org.jooq.Condition;
import org.jooq.Field;
import org.jooq.impl.DSL;

/**
 * Shared jOOQ predicate helpers.
 *
 * <p>Centralizes the null-safe organization scoping used across read paths. A
 * {@code null} organization id originates from
 * {@code CurrentUserContext.getEffectiveOrganizationId()} for a super
 * administrator, who is intentionally allowed to operate across every tenant.
 * Applying {@code organization_id = NULL} would match no rows, so a null id must
 * instead yield an empty predicate that leaves the query unscoped.</p>
 */
public final class JooqConditions {

    private JooqConditions() {
    }

    /**
     * Builds an organization-scope predicate that is null-safe.
     *
     * @param orgIdField     the {@code organization_id} field to filter on
     * @param organizationId the effective organization id; {@code null} means
     *                       "no organization filter" (super administrator)
     * @return {@code orgIdField.eq(organizationId)} when the id is present, or
     *         {@link DSL#noCondition()} when it is {@code null}
     */
    public static Condition organizationScope(Field<Long> orgIdField, Long organizationId) {
        return organizationId == null ? DSL.noCondition() : orgIdField.eq(organizationId);
    }
}
