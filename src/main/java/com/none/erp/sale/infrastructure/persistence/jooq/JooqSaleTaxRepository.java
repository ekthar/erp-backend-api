package com.none.erp.sale.infrastructure.persistence.jooq;

import com.none.erp.sale.domain.model.SaleTax;
import com.none.erp.sale.domain.repository.SaleTaxRepository;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSaleTaxRepository implements SaleTaxRepository {
    private final DSLContext dsl;

    public JooqSaleTaxRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    @Transactional
    public void createAll(Long saleId, List<SaleTax> taxes) {
        for (SaleTax tax : taxes) {
            dsl.insertInto(table("sale_taxes"))
                    .set(field("sale_id", Long.class), saleId)
                    .set(field("tax_code", String.class), tax.taxCode())
                    .set(field("tax_component", String.class), tax.taxComponent())
                    .set(field("rate", BigDecimal.class), tax.rate())
                    .set(field("taxable_amount", BigDecimal.class), tax.taxableAmount())
                    .set(field("tax_amount", BigDecimal.class), tax.taxAmount())
                    .execute();
        }
    }

    @Override
    @Transactional
    public void deleteBySaleId(Long saleId) {
        dsl.deleteFrom(table("sale_taxes"))
                .where(field("sale_id", Long.class).eq(saleId))
                .execute();
    }

    @Override
    @Transactional
    public void replaceAll(Long saleId, Long organizationId, List<SaleTax> taxes) {
        dsl.deleteFrom(table("sale_taxes"))
                .where(field("sale_id", Long.class).eq(saleId))
                .andExists(selectOne().from(table("sales"))
                        .where(field("sales.id", Long.class).eq(saleId))
                        .and(field("sales.organization_id", Long.class).eq(organizationId)))
                .execute();
        createAll(saleId, taxes);
    }
}
