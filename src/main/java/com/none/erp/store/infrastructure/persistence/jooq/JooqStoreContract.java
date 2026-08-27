package com.none.erp.store.infrastructure.persistence.jooq;

import com.none.erp.store.contract.StoreContract;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqStoreContract implements StoreContract {

    private final DSLContext dsl;

    public JooqStoreContract(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public boolean existsByIdAndOrganizationId(Long storeId, Long organizationId) {
        return dsl.fetchExists(selectOne()
                .from(table("stores"))
                .where(field("id", Long.class).eq(storeId))
                .and(field("organization_id", Long.class).eq(organizationId)));
    }
}
