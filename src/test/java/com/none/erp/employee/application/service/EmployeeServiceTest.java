package com.none.erp.employee.application.service;

import com.none.erp.employee.application.dto.EmployeeDto.CreateEmployeeRequest;
import com.none.erp.employee.application.dto.EmployeeDto.UpdateEmployeeRequest;
import com.none.erp.employee.domain.model.Employee;
import com.none.erp.employee.domain.repository.EmployeeRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.support.CurrentUserContextSupport;
import com.none.erp.support.DomainFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    @Mock
    EmployeeRepository employeeRepository;

    @InjectMocks
    EmployeeService service;

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    @Test
    void createEmployeeUpperCasesCodeAndScopesToCallerOrganization() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(employeeRepository.existsByEmployeeCodeAndOrganizationId("EMP-1", ORG_ID)).thenReturn(false);
        when(employeeRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var response = service.createEmployee(null,
                new CreateEmployeeRequest("emp-1", "Alice", "+100", "Cashier"));

        ArgumentCaptor<Employee> captor = ArgumentCaptor.forClass(Employee.class);
        verify(employeeRepository).save(captor.capture());
        assertThat(captor.getValue().getEmployeeCode()).isEqualTo("EMP-1");
        assertThat(captor.getValue().getOrganizationId()).isEqualTo(ORG_ID);
        assertThat(response.employeeCode()).isEqualTo("EMP-1");
        verify(employeeRepository).existsByEmployeeCodeAndOrganizationId("EMP-1", ORG_ID);
    }

    @Test
    void createEmployeeRejectsDuplicateCodeAndNeverSaves() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(employeeRepository.existsByEmployeeCodeAndOrganizationId("EMP-1", ORG_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.createEmployee(null,
                new CreateEmployeeRequest("emp-1", "Alice", "+100", "Cashier")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void getEmployeeByIdReturnsMappedResponseScopedToOrganization() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(employeeRepository.findByIdAndOrganizationId(5L, ORG_ID))
                .thenReturn(Optional.of(DomainFixtures.employee(5L, ORG_ID)));

        var response = service.getEmployeeById(5L);

        assertThat(response.id()).isEqualTo(5L);
        verify(employeeRepository).findByIdAndOrganizationId(5L, ORG_ID);
    }

    @Test
    void getEmployeeByIdThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(employeeRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getEmployeeById(5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Employee not found");
    }

    @Test
    void getAllEmployeesUsesOffsetAndOrgScope() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        var pageResult = new ResponseDto.PageResult<>(List.of(DomainFixtures.employee(1L, ORG_ID)), 1L);
        when(employeeRepository.findAllByOrganizationId(ORG_ID, "al", 10, 20)).thenReturn(pageResult);

        PageResponse<?> page = service.getAllEmployees("al", 2, 10);

        assertThat(page.totalElements()).isEqualTo(1L);
        verify(employeeRepository).findAllByOrganizationId(ORG_ID, "al", 10, 20);
    }

    @Test
    void updateEmployeePreservesCodeAndCreatedAt() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Employee existing = DomainFixtures.employee(5L, ORG_ID, "EMP-5", "Alice");
        when(employeeRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(employeeRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        service.updateEmployee(5L, new UpdateEmployeeRequest("Bob", "+200", "Manager", true));

        ArgumentCaptor<Employee> captor = ArgumentCaptor.forClass(Employee.class);
        verify(employeeRepository).save(captor.capture());
        Employee saved = captor.getValue();
        assertThat(saved.getEmployeeCode()).isEqualTo("EMP-5");
        assertThat(saved.getCreatedAt()).isEqualTo(existing.getCreatedAt());
        assertThat(saved.getName()).isEqualTo("Bob");
    }

    @Test
    void updateEmployeeFallsBackToExistingActiveWhenNull() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Employee existing = DomainFixtures.employee(5L, ORG_ID);
        when(employeeRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(employeeRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var response = service.updateEmployee(5L, new UpdateEmployeeRequest("Bob", "+200", "Manager", null));

        assertThat(response.isActive()).isEqualTo(existing.isActive());
    }

    @Test
    void updateEmployeeThrowsWhenNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(employeeRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateEmployee(5L,
                new UpdateEmployeeRequest("Bob", "+200", "Manager", true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Employee not found");
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void deleteEmployeeThrowsWhenDeleteReturnsFalse() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(employeeRepository.deleteByIdAndOrganizationId(5L, ORG_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.deleteEmployee(5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Employee not found");
    }

    @Test
    void deleteEmployeeSucceedsWhenDeleteReturnsTrue() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(employeeRepository.deleteByIdAndOrganizationId(5L, ORG_ID)).thenReturn(true);

        service.deleteEmployee(5L);

        verify(employeeRepository).deleteByIdAndOrganizationId(5L, ORG_ID);
    }
}
