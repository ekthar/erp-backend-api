package com.none.erp.employee.domain.repository;

import com.none.erp.employee.domain.model.Employee;
import com.none.erp.shared.application.dto.ResponseDto;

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