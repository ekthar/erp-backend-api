package com.none.erp.sale.infrastructure.persistence.jooq;

import com.none.erp.sale.domain.repository.SaleNumberRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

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
    public long nextNumber(Long organizationId, Long storeId, LocalDate financialYearStart) {
        Record result = dsl.insertInto(table("sale_sequences"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("store_id", Long.class), storeId)
                .set(field("financial_year_start", LocalDate.class), financialYearStart)
                .set(field("last_number", Long.class), 1L)
                .onConflict(field("organization_id", Long.class), field("store_id", Long.class),
                        field("financial_year_start", LocalDate.class))
                .doUpdate()
                // Table-qualified reference: an unqualified "last_number" is ambiguous in the
                // ON CONFLICT DO UPDATE SET projection on Postgres 16 (excluded row vs target row).
                .set(field("last_number", Long.class), field("sale_sequences.last_number", Long.class).add(1L))
                .returning(field("last_number", Long.class))
                .fetchOne();
        if (result == null || result.get(field("last_number", Long.class)) == null) {
            throw new IllegalStateException("Unable to allocate sale number");
        }
        return result.get(field("last_number", Long.class));
    }
}
