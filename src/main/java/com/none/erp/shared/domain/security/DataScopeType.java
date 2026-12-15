package com.none.erp.shared.domain.security;

/**
 * Data scope identifiers matching the values stored in the database schema.
 * Resolved from a user's permission scopes and applied as row-level query
 * filters by {@code DataScopeEvaluator}.
 *
 * <p>Lives in {@code shared.domain} so that domain-layer repository ports can
 * reference it without depending on infrastructure.</p>
 */
public enum DataScopeType {
    ALL,
    ORGANIZATION,
    DEPARTMENT,
    CREATED_OR_ASSIGNED,
    CREATED_BY,
    ASSIGNED_TO
}
