package com.none.erp.employee.application.service;

import com.none.erp.employee.application.dto.EmployeeDto;
import com.none.erp.employee.domain.repository.EmployeeAttendanceRepository;
import com.none.erp.employee.domain.repository.EmployeeAttendanceRepository.AttendanceRow;
import com.none.erp.employee.domain.repository.EmployeeRepository;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class EmployeeAttendanceService {

    private final EmployeeAttendanceRepository employeeAttendanceRepository;
    private final EmployeeRepository employeeRepository;

    public EmployeeAttendanceService(EmployeeAttendanceRepository employeeAttendanceRepository,
                                     EmployeeRepository employeeRepository) {
        this.employeeAttendanceRepository = employeeAttendanceRepository;
        this.employeeRepository = employeeRepository;
    }

    @Transactional
    public EmployeeDto.AttendanceResponse recordAttendance(EmployeeDto.AttendanceRequest request) {
        Long org = requiredOrg();
        if (employeeRepository.findByIdAndOrganizationId(request.employeeId(), org).isEmpty()) {
            throw new IllegalArgumentException("Employee does not belong to the organization");
        }
        AttendanceRow row = employeeAttendanceRepository
                .insert(org,
                        request.employeeId(),
                        request.attendanceDate(),
                        request.status().trim().toUpperCase(Locale.ROOT),
                        request.checkIn(),
                        request.checkOut(),
                        request.notes(),
                        currentUser())
                .orElseThrow(() -> new IllegalStateException("Attendance was not recorded"));
        return attendance(row);
    }

    private Long requiredOrg() {
        Long id = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        if (id == null) {
            throw new MissingOrganizationContextException();
        }
        return id;
    }

    private Long currentUser() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private EmployeeDto.AttendanceResponse attendance(AttendanceRow row) {
        return new EmployeeDto.AttendanceResponse(
                row.id(), row.organizationId(), row.employeeId(), row.attendanceDate(), row.status(),
                row.checkIn(), row.checkOut(), row.notes());
    }
}
