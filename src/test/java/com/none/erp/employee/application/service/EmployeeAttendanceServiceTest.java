package com.none.erp.employee.application.service;

import com.none.erp.employee.application.dto.EmployeeDto.AttendanceRequest;
import com.none.erp.employee.domain.model.Employee;
import com.none.erp.employee.domain.repository.EmployeeAttendanceRepository;
import com.none.erp.employee.domain.repository.EmployeeAttendanceRepository.AttendanceRow;
import com.none.erp.employee.domain.repository.EmployeeRepository;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.support.CurrentUserContextSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit coverage for {@link EmployeeAttendanceService} against the
 * {@link EmployeeAttendanceRepository} port: happy path mapping, the null-row failure branch,
 * the organization-context requirement, and the employee-org validation gate.
 */
@ExtendWith(MockitoExtension.class)
class EmployeeAttendanceServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    @Mock
    private EmployeeAttendanceRepository employeeAttendanceRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    private EmployeeAttendanceService service;

    @BeforeEach
    void setUp() {
        service = new EmployeeAttendanceService(employeeAttendanceRepository, employeeRepository);
    }

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    @Test
    void recordAttendanceThrowsWhenInsertReturnsNullRow() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(employeeRepository.findByIdAndOrganizationId(9L, ORG_ID))
                .thenReturn(Optional.of(mock(Employee.class)));
        when(employeeAttendanceRepository.insert(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.recordAttendance(
                new AttendanceRequest(9L, LocalDate.now(), "present", null, null, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Attendance was not recorded");
    }

    @Test
    void recordAttendanceReturnsResponseOnHappyPath() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        LocalDate day = LocalDate.of(2026, 3, 2);
        when(employeeRepository.findByIdAndOrganizationId(9L, ORG_ID))
                .thenReturn(Optional.of(mock(Employee.class)));
        when(employeeAttendanceRepository.insert(
                eq(ORG_ID), eq(9L), eq(day), eq("PRESENT"), any(), any(), any(), eq(USER_ID)))
                .thenReturn(Optional.of(new AttendanceRow(11L, ORG_ID, 9L, day, "PRESENT", null, null, null)));

        var response = service.recordAttendance(new AttendanceRequest(9L, day, "present", null, null, null));

        assertThat(response.id()).isEqualTo(11L);
        assertThat(response.status()).isEqualTo("PRESENT");
    }

    @Test
    void recordAttendanceRejectsEmployeeFromAnotherOrganization() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(employeeRepository.findByIdAndOrganizationId(9L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.recordAttendance(
                new AttendanceRequest(9L, LocalDate.now(), "present", null, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not belong to the organization");

        verifyNoInteractions(employeeAttendanceRepository);
    }

    @Test
    void recordAttendanceRequiresOrganizationContext() {
        CurrentUserContextSupport.asSuperAdmin(USER_ID);

        assertThatThrownBy(() -> service.recordAttendance(
                new AttendanceRequest(9L, LocalDate.now(), "present", null, null, null)))
                .isInstanceOf(MissingOrganizationContextException.class);
    }
}
