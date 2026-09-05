package com.none.erp.organization.infrastructure.persistence.jooq;

import com.none.erp.organization.contract.OrganizationContract;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqOrganizationContract implements OrganizationContract {

    private final DSLContext dsl;

    public JooqOrganizationContract(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<String> findCodeById(Long organizationId) {
        return dsl.select(field("code", String.class))
                .from(table("organizations"))
                .where(field("id", Long.class).eq(organizationId))
                .fetchOptional(field("code", String.class));
    }
}
