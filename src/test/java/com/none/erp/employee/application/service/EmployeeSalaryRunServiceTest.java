package com.none.erp.employee.application.service;

import com.none.erp.employee.application.dto.EmployeeDto.SalaryRunRequest;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.support.CurrentUserContextSupport;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.InsertResultStep;
import org.jooq.InsertReturningStep;
import org.jooq.InsertSetMoreStep;
import org.jooq.InsertSetStep;
import org.jooq.Record;
import org.jooq.UpdateConditionStep;
import org.jooq.UpdateResultStep;
import org.jooq.UpdateReturningStep;
import org.jooq.UpdateSetFirstStep;
import org.jooq.UpdateSetMoreStep;
import org.jooq.UpdateWhereStep;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.nullable;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/**
 * Builder-mock coverage for {@link EmployeeSalaryRunService} (same DSLContext-direct style as
 * the other RETURNS_SELF service tests): period validation, null-row failure branches, the
 * draft-only approve guard, and the org-context guard.
 */
@ExtendWith(MockitoExtension.class)
class EmployeeSalaryRunServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    private DSLContext dsl;
    private EmployeeSalaryRunService service;

    private InsertSetStep<Record> insertBuilder;
    private UpdateSetFirstStep<Record> updateBuilder;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        dsl = mock(DSLContext.class);
        service = new EmployeeSalaryRunService(dsl);

        insertBuilder = mock(InsertSetStep.class, withSettings()
                .defaultAnswer(RETURNS_SELF)
                .extraInterfaces(InsertSetMoreStep.class, InsertReturningStep.class, InsertResultStep.class));
        lenient().doReturn(insertBuilder).when(dsl).insertInto(any(org.jooq.Table.class));
        lenient().doReturn(insertBuilder).when(insertBuilder).set(any(Field.class), nullable(Object.class));
        lenient().doReturn(insertBuilder).when((InsertReturningStep<Record>) insertBuilder).returning();
        lenient().doReturn(insertBuilder).when((InsertReturningStep<Record>) insertBuilder)
                .returning(any(Field.class));

        updateBuilder = mock(UpdateSetFirstStep.class, withSettings()
                .defaultAnswer(RETURNS_SELF)
                .extraInterfaces(UpdateSetMoreStep.class, UpdateConditionStep.class,
                        UpdateReturningStep.class, UpdateResultStep.class));
        lenient().doReturn(updateBuilder).when(dsl).update(any(org.jooq.Table.class));
        lenient().doReturn(updateBuilder).when((UpdateSetMoreStep<Record>) updateBuilder)
                .set(any(Field.class), nullable(Object.class));
        lenient().doReturn(updateBuilder).when((UpdateWhereStep<Record>) updateBuilder)
                .where(any(org.jooq.Condition.class));
        lenient().doReturn(updateBuilder).when((UpdateConditionStep<Record>) updateBuilder)
                .and(any(org.jooq.Condition.class));
        lenient().doReturn(updateBuilder).when((UpdateReturningStep<Record>) updateBuilder).returning();
    }

    private InsertResultStep<Record> insertResult() {
        return (InsertResultStep<Record>) insertBuilder;
    }

    private UpdateResultStep<Record> updateResult() {
        return (UpdateResultStep<Record>) updateBuilder;
    }

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    @Test
    void createSalaryRunRejectsPeriodEndBeforeStart() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);

        assertThatThrownBy(() -> service.createSalaryRun(new SalaryRunRequest(
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 1), BigDecimal.TEN)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Salary period is invalid");
    }

    @Test
    void createSalaryRunThrowsWhenInsertReturnsNullRow() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(insertResult().fetchOne()).thenReturn(null);

        assertThatThrownBy(() -> service.createSalaryRun(new SalaryRunRequest(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), BigDecimal.TEN)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Salary run was not created");
    }

    @Test
    void approveSalaryRunThrowsWhenDraftNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(updateResult().fetchOne()).thenReturn(null);

        assertThatThrownBy(() -> service.approveSalaryRun(1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Draft salary run was not found");
    }

    @Test
    void approveSalaryRunRequiresOrganizationContext() {
        CurrentUserContextSupport.asSuperAdmin(USER_ID);

        assertThatThrownBy(() -> service.approveSalaryRun(1L))
                .isInstanceOf(MissingOrganizationContextException.class);
    }
}
