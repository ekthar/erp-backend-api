package com.none.erp.employee.application.service;

import com.none.erp.employee.application.dto.EmployeeDto;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Locale;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Service
public class EmployeeAttendanceService {

    private final DSLContext dsl;

    public EmployeeAttendanceService(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Transactional
    public EmployeeDto.AttendanceResponse recordAttendance(EmployeeDto.AttendanceRequest request) {
        Long org = requiredOrg();
        Record row = dsl.insertInto(table("employee_attendance"))
                .set(field("organization_id", Long.class), org)
                .set(field("employee_id", Long.class), request.employeeId())
                .set(field("attendance_date", LocalDate.class), request.attendanceDate())
                .set(field("status", String.class), request.status().trim().toUpperCase(Locale.ROOT))
                .set(field("check_in", OffsetDateTime.class), request.checkIn())
                .set(field("check_out", OffsetDateTime.class), request.checkOut())
                .set(field("notes", String.class), request.notes())
                .set(field("created_by", Long.class), currentUser())
                .set(field("updated_by", Long.class), currentUser())
                .returning().fetchOne();
        if (row == null) {
            throw new IllegalStateException("Attendance was not recorded");
        }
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

    private EmployeeDto.AttendanceResponse attendance(Record r) {
        return new EmployeeDto.AttendanceResponse(
                r.get("id", Long.class), r.get("organization_id", Long.class), r.get("employee_id", Long.class),
                r.get("attendance_date", LocalDate.class), r.get("status", String.class),
                r.get("check_in", OffsetDateTime.class), r.get("check_out", OffsetDateTime.class),
                r.get("notes", String.class));
    }
}
