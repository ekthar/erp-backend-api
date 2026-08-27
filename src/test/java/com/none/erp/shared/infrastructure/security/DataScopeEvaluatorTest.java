package com.none.erp.shared.infrastructure.security;

import org.jooq.Condition;
import org.jooq.Field;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DataScopeEvaluatorTest {
    private final DataScopeEvaluator evaluator = new DataScopeEvaluator();
    private final Field<Long> organizationId = DSL.field("organization_id", Long.class);
    private final Field<Long> storeId = DSL.field("store_id", Long.class);
    private final Field<Long> createdBy = DSL.field("created_by", Long.class);
    private final Field<Long> assignedTo = DSL.field("assigned_to", Long.class);

    @AfterEach
    void clear() { CurrentUserContext.clear(); }

    @Test
    void organizationScopeAlwaysIncludesCurrentTenant() {
        CurrentUserContext.set(7L, 42L);

        Condition condition = evaluator.buildCondition(organizationId, storeId, createdBy, assignedTo,
                DataScopeEvaluator.ScopeType.ORGANIZATION);

        assertThat(condition.toString()).contains("organization_id").contains("42");
    }

    @Test
    void departmentScopeRequiresTheActiveStore() {
        CurrentUserContext.set(7L, 42L, List.of("CASHIER"), 9L);

        Condition condition = evaluator.buildCondition(organizationId, storeId, createdBy, assignedTo,
                DataScopeEvaluator.ScopeType.DEPARTMENT);

        assertThat(condition.toString()).contains("organization_id").contains("store_id").contains("9");
    }

    @Test
    void createdOrAssignedScopeAddsBothOwnershipPredicates() {
        CurrentUserContext.set(7L, 42L);

        Condition condition = evaluator.buildCondition(organizationId, storeId, createdBy, assignedTo,
                DataScopeEvaluator.ScopeType.CREATED_OR_ASSIGNED);

        assertThat(condition.toString()).contains("organization_id").contains("created_by").contains("assigned_to");
    }

    @Test
    void missingActiveStoreDeniesDepartmentScope() {
        CurrentUserContext.set(7L, 42L);

        Condition condition = evaluator.buildCondition(organizationId, storeId, createdBy, assignedTo,
                DataScopeEvaluator.ScopeType.DEPARTMENT);

        assertThat(condition).isEqualTo(DSL.falseCondition());
    }

    @Test
    void superadminBypassesScopeFiltering() {
        CurrentUserContext.set(1L, 42L, List.of("SUPERADMIN"), null);

        Condition condition = evaluator.buildCondition(organizationId, storeId, createdBy, assignedTo,
                DataScopeEvaluator.ScopeType.CREATED_BY);

        assertThat(condition).isEqualTo(DSL.trueCondition());
    }

    @Test
    void missingUserContextDeniesAccess() {
        Condition condition = evaluator.buildCondition(organizationId, storeId, createdBy, assignedTo,
                DataScopeEvaluator.ScopeType.ORGANIZATION);

        assertThat(condition).isEqualTo(DSL.falseCondition());
    }
}
