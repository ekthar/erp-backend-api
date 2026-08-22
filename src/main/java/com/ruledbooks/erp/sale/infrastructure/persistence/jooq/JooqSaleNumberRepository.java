package com.ruledbooks.erp.sale.infrastructure.persistence.jooq;

import com.ruledbooks.erp.sale.domain.repository.SaleNumberRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSaleNumberRepository implements SaleNumberRepository {
    private final DSLContext dsl;

    public JooqSaleNumberRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    @Transactional
    public long nextNumber(Long organizationId, Long storeId, LocalDate financialYearStart) {
        Record result = dsl.insertInto(table("sale_sequences"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("store_id", Long.class), storeId)
                .set(field("financial_year_start", LocalDate.class), financialYearStart)
                .set(field("last_number", Long.class), 1L)
                .onConflict(field("organization_id", Long.class), field("store_id", Long.class),
                        field("financial_year_start", LocalDate.class))
                .doUpdate()
                .set(field("last_number", Long.class), field("last_number", Long.class).add(1L))
                .returning(field("last_number", Long.class))
                .fetchOne();
        if (result == null || result.get(field("last_number", Long.class)) == null) {
            throw new IllegalStateException("Unable to allocate sale number");
        }
        return result.get(field("last_number", Long.class));
    }
}
