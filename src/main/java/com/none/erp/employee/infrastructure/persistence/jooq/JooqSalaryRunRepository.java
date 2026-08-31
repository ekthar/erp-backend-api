package com.none.erp.employee.infrastructure.persistence.jooq;

import com.none.erp.employee.domain.repository.SalaryRunRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSalaryRunRepository implements SalaryRunRepository {

    private final DSLContext dsl;

    public JooqSalaryRunRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<SalaryRunRow> insert(Long organizationId, LocalDate periodStart, LocalDate periodEnd,
                                         BigDecimal totalAmount, Long createdBy) {
        Record row = dsl.insertInto(table("salary_runs"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("period_start", LocalDate.class), periodStart)
                .set(field("period_end", LocalDate.class), periodEnd)
                .set(field("total_amount", BigDecimal.class), totalAmount)
                .set(field("created_by", Long.class), createdBy)
                .returning()
                .fetchOne();
        return Optional.ofNullable(row).map(this::toRow);
    }

    @Override
    public Optional<SalaryRunRow> updateStatus(Long id, Long organizationId, String expectedStatus,
                                               String newStatus, Long approvedBy, OffsetDateTime updatedAt) {
        Record row = dsl.update(table("salary_runs"))
                .set(field("status", String.class), newStatus)
                .set(field("approved_by", Long.class), approvedBy)
                .set(field("updated_at"), updatedAt)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("status", String.class).eq(expectedStatus))
                .returning()
                .fetchOne();
        return Optional.ofNullable(row).map(this::toRow);
    }

    private SalaryRunRow toRow(Record record) {
        return new SalaryRunRow(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("period_start", LocalDate.class),
                record.get("period_end", LocalDate.class),
                record.get("status", String.class),
                record.get("total_amount", BigDecimal.class));
    }
}
