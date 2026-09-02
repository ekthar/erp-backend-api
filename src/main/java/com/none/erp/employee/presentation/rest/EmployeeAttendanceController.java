package com.none.erp.employee.presentation.rest;

import com.none.erp.employee.application.dto.EmployeeDto;
import com.none.erp.employee.application.service.EmployeeAttendanceService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/employees/attendance")
@Tag(name = "Employee Attendance", description = "Daily employee attendance recording")
public class EmployeeAttendanceController {

    private final EmployeeAttendanceService service;

    public EmployeeAttendanceController(EmployeeAttendanceService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('employees:attendance')")
    public ResponseEntity<EmployeeDto.AttendanceResponse> record(@Valid @RequestBody EmployeeDto.AttendanceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.recordAttendance(request));
    }
}
