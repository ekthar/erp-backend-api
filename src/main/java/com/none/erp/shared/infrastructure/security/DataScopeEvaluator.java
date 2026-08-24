package com.none.erp.shared.infrastructure.security;

import org.jooq.Condition;
import org.jooq.Field;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Optional;

@Component
public class DataScopeEvaluator {

    /**
     * Enum matching the data scope identifiers stored in the database schema.
     */
    public enum ScopeType {
        ALL,
        ORGANIZATION,
        DEPARTMENT,
        CREATED_OR_ASSIGNED,
        CREATED_BY,
        ASSIGNED_TO
    }

    /**
     * Builds a jOOQ Condition based on the CurrentUserContext and the entity's columns.
     *
     * @param orgIdField      Field representing organization_id (can be null if table is non-tenant)
     * @param createdByField  Field representing created_by user ID (can be null)
     * @param assignedToField Field representing assigned_to user ID (can be null)
     * @param scope           The evaluated ScopeType for the user's action/permission
     * @return jOOQ Condition to apply to the query
     */
    public Condition buildCondition(
            Field<Long> orgIdField,
            Field<Long> storeIdField,
            Field<Long> createdByField,
            Field<Long> assignedToField,
            ScopeType scope
    ) {
        if (CurrentUserContext.isSuperAdmin() || scope == ScopeType.ALL) {
            return DSL.trueCondition();
        }

        Optional<Long> currentUserIdOpt = CurrentUserContext.getCurrentUserId();
        Optional<Long> currentOrgIdOpt = CurrentUserContext.getCurrentOrganizationId();

        if (currentUserIdOpt.isEmpty()) {
            return DSL.falseCondition();
        }

        Long userId = currentUserIdOpt.get();
        Long orgId = currentOrgIdOpt.orElse(null);

        Condition condition = DSL.noCondition();

        // Base Tenant Isolation
        if (orgIdField != null) {
            if (orgId == null) return DSL.falseCondition();
            condition = condition.and(orgIdField.eq(orgId));
        }

        ScopeType targetScope = (scope != null) ? scope : ScopeType.ORGANIZATION;

        switch (targetScope) {
            case ORGANIZATION:
                break;

            case DEPARTMENT:
                if (storeIdField != null) {
                    Optional<Long> activeStoreIdOpt = CurrentUserContext.getCurrentActiveStoreId();
                    if (activeStoreIdOpt.isPresent()) {
                        condition = condition.and(storeIdField.eq(activeStoreIdOpt.get()));
                    } else {
                        return DSL.falseCondition();
                    }
                }
                break;

            case CREATED_BY:
                if (createdByField != null) {
                    condition = condition.and(createdByField.eq(userId));
                } else {
                    return DSL.falseCondition();
                }
                break;

            case ASSIGNED_TO:
                if (assignedToField != null) {
                    condition = condition.and(assignedToField.eq(userId));
                } else {
                    return DSL.falseCondition();
                }
                break;

            case CREATED_OR_ASSIGNED:
                Condition ownership = DSL.falseCondition();
                if (createdByField != null) {
                    ownership = ownership.or(createdByField.eq(userId));
                }
                if (assignedToField != null) {
                    ownership = ownership.or(assignedToField.eq(userId));
                }
                condition = condition.and(ownership);
                break;

            default:
                break;
        }

        return condition;
    }
}