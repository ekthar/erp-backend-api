package com.none.erp.customer.infrastructure.persistence.jooq;

import com.none.erp.customer.contract.PartyContract;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqPartyContract implements PartyContract {

    private final DSLContext dsl;

    public JooqPartyContract(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public boolean isSupplierInOrganization(Long organizationId, Long supplierId) {
        return dsl.fetchExists(selectOne()
                .from(table("parties"))
                .where(field("parties.id", Long.class).eq(supplierId))
                .and(field("parties.organization_id", Long.class).eq(organizationId))
                .and(field("parties.party_type", String.class).eq("SUPPLIER")));
    }
}
