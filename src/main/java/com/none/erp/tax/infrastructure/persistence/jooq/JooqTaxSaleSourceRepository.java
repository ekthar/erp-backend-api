package com.none.erp.tax.infrastructure.persistence.jooq;

import com.none.erp.tax.domain.repository.TaxSaleSourceRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqTaxSaleSourceRepository implements TaxSaleSourceRepository {

    private final DSLContext dsl;

    public JooqTaxSaleSourceRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<SaleSource> findSaleSource(Long organizationId, Long saleId) {
        Record sale = dsl.select(
                        field("store_id", Long.class),
                        field("customer_id", Long.class),
                        field("business_date", LocalDate.class),
                        field("status", String.class))
                .from(table("sales"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(saleId))
                .fetchOne();
        return Optional.ofNullable(sale)
                .map(row -> new SaleSource(
                        row.get(field("store_id", Long.class)),
                        row.get(field("customer_id", Long.class)),
                        row.get(field("business_date", LocalDate.class)),
                        row.get(field("status", String.class))));
    }
}
