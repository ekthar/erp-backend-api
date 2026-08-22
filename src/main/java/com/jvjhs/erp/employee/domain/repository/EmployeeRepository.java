package com.jvjhs.erp.employee.domain.repository;

import com.jvjhs.erp.employee.domain.model.Employee;
import com.jvjhs.erp.shared.application.dto.ResponseDto;

import java.util.List;
import java.util.Optional;

public interface EmployeeRepository {
    Optional<Employee> findByIdAndOrganizationId(Long id, Long organizationId);
    Optional<Employee> findByEmployeeCodeAndOrganizationId(String employeeCode, Long organizationId);
    ResponseDto.PageResult<Employee> findAllByOrganizationId(Long organizationId, String search, int limit, int offset);
    long countByOrganizationId(Long organizationId);
    boolean existsByEmployeeCodeAndOrganizationId(String employeeCode, Long organizationId);
    Employee save(Employee employee);
    boolean deleteByIdAndOrganizationId(Long id, Long organizationId);
}