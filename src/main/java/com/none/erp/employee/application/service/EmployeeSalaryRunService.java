package com.none.erp.employee.application.service;

import com.none.erp.employee.application.dto.EmployeeDto;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Service
public class EmployeeSalaryRunService {

    private final DSLContext dsl;

    public EmployeeSalaryRunService(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Transactional
    public EmployeeDto.SalaryRunResponse createSalaryRun(EmployeeDto.SalaryRunRequest request) {
        Long org = requiredOrg();
        if (request.periodEnd().isBefore(request.periodStart())) {
            throw new IllegalArgumentException("Salary period is invalid");
        }
        Record row = dsl.insertInto(table("salary_runs"))
                .set(field("organization_id", Long.class), org)
                .set(field("period_start", LocalDate.class), request.periodStart())
                .set(field("period_end", LocalDate.class), request.periodEnd())
                .set(field("total_amount", BigDecimal.class), request.totalAmount())
                .set(field("created_by", Long.class), currentUser())
                .returning().fetchOne();
        if (row == null) {
            throw new IllegalStateException("Salary run was not created");
        }
        return salary(row);
    }

    @Transactional
    public EmployeeDto.SalaryRunResponse approveSalaryRun(Long id) {
        Long org = requiredOrg();
        Record row = dsl.update(table("salary_runs")).set(field("status", String.class), "APPROVED")
                .set(field("approved_by", Long.class), currentUser())
                .set(field("updated_at"), OffsetDateTime.now())
                .where(field("id", Long.class).eq(id)).and(field("organization_id", Long.class).eq(org))
                .and(field("status", String.class).eq("DRAFT"))
                .returning().fetchOne();
        if (row == null) {
            throw new IllegalArgumentException("Draft salary run was not found");
        }
        return salary(row);
    }

    private Long requiredOrg() {
        Long id = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        if (id == null) {
            throw new MissingOrganizationContextException();
        }
        return id;
    }

    private Long currentUser() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private EmployeeDto.SalaryRunResponse salary(Record r) {
        return new EmployeeDto.SalaryRunResponse(
                r.get("id", Long.class), r.get("organization_id", Long.class),
                r.get("period_start", LocalDate.class), r.get("period_end", LocalDate.class),
                r.get("status", String.class), r.get("total_amount", BigDecimal.class));
    }
}
