package com.none.erp.employee.domain.repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;

public interface EmployeeAttendanceRepository {

    record AttendanceRow(
            Long id,
            Long organizationId,
            Long employeeId,
            LocalDate attendanceDate,
            String status,
            OffsetDateTime checkIn,
            OffsetDateTime checkOut,
            String notes
    ) {
    }

    Optional<AttendanceRow> insert(
            Long organizationId,
            Long employeeId,
            LocalDate attendanceDate,
            String status,
            OffsetDateTime checkIn,
            OffsetDateTime checkOut,
            String notes,
            Long createdBy
    );
}
