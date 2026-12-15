package com.none.erp.employee.presentation.rest;

import com.none.erp.employee.application.dto.EmployeeDto;
import com.none.erp.employee.application.service.EmployeeSalaryRunService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/employees/salary-runs")
@Tag(name = "Employee Salary Runs", description = "Payroll period creation and approval")
public class EmployeeSalaryRunController {

    private final EmployeeSalaryRunService service;

    public EmployeeSalaryRunController(EmployeeSalaryRunService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('employees:payroll')")
    public ResponseEntity<EmployeeDto.SalaryRunResponse> create(@Valid @RequestBody EmployeeDto.SalaryRunRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createSalaryRun(request));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('employees:payroll')")
    public ResponseEntity<EmployeeDto.SalaryRunResponse> approve(@PathVariable Long id) {
        return ResponseEntity.ok(service.approveSalaryRun(id));
    }
}
