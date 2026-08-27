package com.none.erp.unit.infrastructure.persistence.jooq;

import com.none.erp.unit.contract.UnitContract;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqUnitContract implements UnitContract {

    private final DSLContext dsl;

    public JooqUnitContract(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public boolean existsInOrganization(Long organizationId, Long unitId) {
        return dsl.fetchExists(selectOne()
                .from(table("units"))
                .where(field("id", Long.class).eq(unitId))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId)));
    }
}
