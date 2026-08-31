package com.none.erp.employee.application.service;

import com.none.erp.employee.application.dto.EmployeeDto.AttendanceRequest;
import com.none.erp.support.CurrentUserContextSupport;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.InsertResultStep;
import org.jooq.InsertReturningStep;
import org.jooq.InsertSetMoreStep;
import org.jooq.InsertSetStep;
import org.jooq.Record;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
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
 * Builder-mock coverage for {@link EmployeeAttendanceService}, which talks to jOOQ's DSLContext
 * directly (same RETURNS_SELF wiring as the servicejob/restaurant service tests).
 */
@ExtendWith(MockitoExtension.class)
class EmployeeAttendanceServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    private DSLContext dsl;
    private EmployeeAttendanceService service;

    private InsertSetStep<Record> insertBuilder;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        dsl = mock(DSLContext.class);
        service = new EmployeeAttendanceService(dsl);

        insertBuilder = mock(InsertSetStep.class, withSettings()
                .defaultAnswer(RETURNS_SELF)
                .extraInterfaces(InsertSetMoreStep.class, InsertReturningStep.class, InsertResultStep.class));
        lenient().doReturn(insertBuilder).when(dsl).insertInto(any(org.jooq.Table.class));
        lenient().doReturn(insertBuilder).when(insertBuilder).set(any(Field.class), nullable(Object.class));
        lenient().doReturn(insertBuilder).when((InsertReturningStep<Record>) insertBuilder).returning();
        lenient().doReturn(insertBuilder).when((InsertReturningStep<Record>) insertBuilder)
                .returning(any(Field.class));
    }

    private InsertResultStep<Record> insertResult() {
        return (InsertResultStep<Record>) insertBuilder;
    }

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    @Test
    void recordAttendanceThrowsWhenInsertReturnsNullRow() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(insertResult().fetchOne()).thenReturn(null);

        assertThatThrownBy(() -> service.recordAttendance(
                new AttendanceRequest(9L, LocalDate.now(), "present", null, null, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Attendance was not recorded");
    }

    @Test
    void recordAttendanceReturnsResponseOnHappyPath() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Record row = mock(Record.class);
        lenient().when(row.get("id", Long.class)).thenReturn(11L);
        when(insertResult().fetchOne()).thenReturn(row);

        var response = service.recordAttendance(
                new AttendanceRequest(9L, LocalDate.now(), "present", null, null, null));

        assertThat(response.id()).isEqualTo(11L);
    }
}
