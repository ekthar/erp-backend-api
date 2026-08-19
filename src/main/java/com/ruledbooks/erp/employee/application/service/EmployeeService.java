package com.ruledbooks.erp.employee.application.service;

import com.ruledbooks.erp.employee.application.dto.EmployeeDto.*;
import com.ruledbooks.erp.employee.domain.model.Employee;
import com.ruledbooks.erp.employee.domain.repository.EmployeeRepository;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;

    public EmployeeService(EmployeeRepository employeeRepository) {
        this.employeeRepository = employeeRepository;
    }

    @Transactional
    public EmployeeResponse createEmployee(CreateEmployeeRequest request) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        String upperCode = request.employeeCode().toUpperCase();

        if (employeeRepository.existsByEmployeeCodeAndOrganizationId(upperCode, organizationId)) {
            throw new IllegalArgumentException("Employee code already exists for this organization: " + upperCode);
        }

        OffsetDateTime now = OffsetDateTime.now();
        Employee employee = new Employee(
                null,
                organizationId,
                upperCode,
                request.name(),
                request.phone(),
                request.designation(),
                true,
                now,
                now
        );

        Employee saved = employeeRepository.save(employee);
        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public EmployeeResponse getEmployeeById(Long id) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        return employeeRepository.findByIdAndOrganizationId(id, organizationId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new IllegalArgumentException("Employee not found with ID: " + id));
    }

    @Transactional(readOnly = true)
    public PageResponse<EmployeeResponse> getAllEmployees(int page, int size) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        int offset = page * size;
        long totalElements = employeeRepository.countByOrganizationId(organizationId);
        List<Employee> employees = employeeRepository.findAllByOrganizationId(organizationId, size, offset);

        List<EmployeeResponse> content = employees.stream()
                .map(this::mapToResponse)
                .toList();

        return PageResponse.of(content, page, size, totalElements);
    }

    @Transactional
    public EmployeeResponse updateEmployee(Long id, UpdateEmployeeRequest request) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        Employee existing = employeeRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Employee not found with ID: " + id));

        Boolean isActive = request.isActive() != null ? request.isActive() : existing.isActive();

        Employee updated = new Employee(
                existing.getId(),
                existing.getOrganizationId(),
                existing.getEmployeeCode(),
                request.name(),
                request.phone(),
                request.designation(),
                isActive,
                existing.getCreatedAt(),
                OffsetDateTime.now()
        );

        Employee saved = employeeRepository.save(updated);
        return mapToResponse(saved);
    }

    @Transactional
    public void deleteEmployee(Long id) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        boolean deleted = employeeRepository.deleteByIdAndOrganizationId(id, organizationId);
        if (!deleted) {
            throw new IllegalArgumentException("Employee not found with ID: " + id);
        }
    }

    private EmployeeResponse mapToResponse(Employee employee) {
        return new EmployeeResponse(
                employee.getId(),
                employee.getOrganizationId(),
                employee.getEmployeeCode(),
                employee.getName(),
                employee.getPhone(),
                employee.getDesignation(),
                employee.isActive(),
                employee.getCreatedAt(),
                employee.getUpdatedAt()
        );
    }
}