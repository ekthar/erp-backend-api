package com.none.erp.employee.application.service;

import com.none.erp.employee.application.dto.EmployeeDto.SalaryRunRequest;
import com.none.erp.employee.domain.repository.SalaryRunRepository;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.support.CurrentUserContextSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit coverage for {@link EmployeeSalaryRunService} against the {@link SalaryRunRepository}
 * port: period validation, null-row failure branches, the draft-only approve guard, and the
 * organization-context requirement.
 */
@ExtendWith(MockitoExtension.class)
class EmployeeSalaryRunServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    @Mock
    private SalaryRunRepository salaryRunRepository;

    private EmployeeSalaryRunService service;

    @BeforeEach
    void setUp() {
        service = new EmployeeSalaryRunService(salaryRunRepository);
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
        verifyNoInteractions(salaryRunRepository);
    }

    @Test
    void createSalaryRunThrowsWhenInsertReturnsNullRow() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(salaryRunRepository.insert(eq(ORG_ID), any(), any(), any(), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createSalaryRun(new SalaryRunRequest(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), BigDecimal.TEN)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Salary run was not created");
    }

    @Test
    void approveSalaryRunThrowsWhenDraftNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(salaryRunRepository.updateStatus(eq(1L), eq(ORG_ID), eq("DRAFT"), eq("APPROVED"), any(), any()))
                .thenReturn(Optional.empty());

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
