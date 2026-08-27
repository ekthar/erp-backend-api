package com.none.erp.warehouse.infrastructure.persistence.jooq;

import com.none.erp.warehouse.contract.WarehouseContract;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqWarehouseContract implements WarehouseContract {

    private final DSLContext dsl;

    public JooqWarehouseContract(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public boolean belongsToStore(Long organizationId, Long storeId, Long warehouseId) {
        return dsl.fetchExists(selectOne()
                .from(table("warehouses").as("w"))
                .join(table("stores").as("s"))
                .on(field("w.store_id", Long.class).eq(field("s.id", Long.class)))
                .where(field("w.id", Long.class).eq(warehouseId))
                .and(field("w.store_id", Long.class).eq(storeId))
                .and(field("s.organization_id", Long.class).eq(organizationId)));
    }
}
