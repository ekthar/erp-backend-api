package com.none.erp.payment.infrastructure.persistence.jooq;

import com.none.erp.payment.application.dto.PaymentRefundDto;
import com.none.erp.payment.domain.enums.PaymentStatus;
import com.none.erp.payment.domain.repository.SalexRepository;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSalexRepository implements SalexRepository {

    private final DSLContext dsl;
    private static final Table<Record> SALES = table("sales");

    public JooqSalexRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    public Optional<BigDecimal> findTotalRefundedAmountBySaleId(Long saleId) {
        Field<BigDecimal> amountField = DSL.field("grand_total", BigDecimal.class);
        Field<Long> saleIdField = DSL.field("id", Long.class);
         Field<String> statusField = DSL.field("status", String.class);

        BigDecimal total = dsl.select(DSL.coalesce(DSL.sum(amountField), BigDecimal.ZERO))
                .from(SALES)
                .where(saleIdField.eq(saleId))
                .and(statusField.ne(PaymentRefundDto.RefundStatus.APPROVED.name()))
                .fetchOne(0, BigDecimal.class);

        return Optional.of(total != null ? total : BigDecimal.ZERO);
    }

    @Override
    public Optional<BigDecimal> findTotalAmountById(Long id) {
        Field<BigDecimal> amountField = DSL.field("grand_total", BigDecimal.class);
        Field<Long> idField = DSL.field("id", Long.class);

        BigDecimal amount = dsl.select(amountField)
                .from(SALES)
                .where(idField.eq(id))
                .and(field("status").eq(PaymentStatus.COMPLETED.name()))
                .fetchOne(0, BigDecimal.class);

        return Optional.ofNullable(amount);
    }
    
    public Optional<BigDecimal> findTotalAmountById(Long id, Long organizationId) {
        Field<BigDecimal> amountField = DSL.field("grand_total", BigDecimal.class);
        Field<Long> idField = DSL.field("id", Long.class);
        BigDecimal amount = dsl.select(amountField)
                .from(SALES)
                .where(idField.eq(id))
                .and(DSL.field("organization_id", Long.class).eq(organizationId))
                .and(DSL.field("status", String.class).eq(PaymentStatus.COMPLETED.name()))
                .fetchOne(0, BigDecimal.class);
        return Optional.ofNullable(amount);
    }
}
