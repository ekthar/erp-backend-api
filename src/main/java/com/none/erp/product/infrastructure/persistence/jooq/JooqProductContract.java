package com.none.erp.product.infrastructure.persistence.jooq;

import com.none.erp.product.contract.ProductContract;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqProductContract implements ProductContract {

    private final DSLContext dsl;

    public JooqProductContract(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public boolean existsInOrganization(Long organizationId, Long productId) {
        return dsl.fetchExists(selectOne()
                .from(table("products"))
                .where(field("id", Long.class).eq(productId))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId)));
    }

    @Override
    public boolean productUnitBelongsToProduct(Long organizationId, Long productId, Long productUnitId) {
        return dsl.fetchExists(selectOne()
                .from(table("product_units").as("pu"))
                .join(table("products").as("p"))
                .on(field("pu.product_id", Long.class).eq(field("p.id", Long.class)))
                .where(field("pu.id", Long.class).eq(productUnitId))
                .and(field("pu.product_id", Long.class).eq(productId))
                .and(JooqConditions.organizationScope(field("pu.organization_id", Long.class), organizationId))
                .and(JooqConditions.organizationScope(field("p.organization_id", Long.class), organizationId)));
    }
}
