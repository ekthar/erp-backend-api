package com.jvjhs.erp.employee.presentation.rest;

import com.jvjhs.erp.employee.application.dto.EmployeeDto.*;
import com.jvjhs.erp.employee.application.service.EmployeeService;
import com.jvjhs.erp.shared.application.dto.ApiErrorResponse;
import com.jvjhs.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/employees")
@Tag(name = "Employees", description = "Endpoints for managing organization employee records")
public class EmployeeController {

    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('employees:create')")
    @Operation(summary = "Create a new employee", description = "Creates an employee within the current organization domain.")
    public ResponseEntity<EmployeeResponse> create(
            @RequestHeader(value = "X-Target-Organization-Id") Long targetOrganizationId,
            @Valid @RequestBody CreateEmployeeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(employeeService.createEmployee(targetOrganizationId, request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('employees:read')")
    @Operation(summary = "Get employee by ID")
    public ResponseEntity<EmployeeResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(employeeService.getEmployeeById(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('employees:read')")
    @Operation(summary = "List paginated employees", description = "Retrieves a paginated collection of organization employees.")
    public ResponseEntity<PageResponse<EmployeeResponse>> getAll(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(employeeService.getAllEmployees(search, page, size));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('employees:update')")
    @Operation(summary = "Update employees information", description = "Update organization employees information.")
    public ResponseEntity<EmployeeResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateEmployeeRequest request) {
        return ResponseEntity.ok(employeeService.updateEmployee(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('employees:delete')")
    @Operation(summary = "Delete single employees information", description = "Delete organization employees information.")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        employeeService.deleteEmployee(id);
        return ResponseEntity.noContent().build();
    }
}