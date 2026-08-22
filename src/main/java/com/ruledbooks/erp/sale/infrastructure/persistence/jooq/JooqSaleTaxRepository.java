package com.ruledbooks.erp.sale.infrastructure.persistence.jooq;

import com.ruledbooks.erp.sale.domain.model.SaleTax;
import com.ruledbooks.erp.sale.domain.repository.SaleTaxRepository;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.jooq.impl.DSL.field;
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
}
