package com.none.erp.employee.infrastructure.persistence.jooq;

import com.none.erp.employee.domain.repository.EmployeeAttendanceRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqEmployeeAttendanceRepository implements EmployeeAttendanceRepository {

    private final DSLContext dsl;

    public JooqEmployeeAttendanceRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<AttendanceRow> insert(Long organizationId, Long employeeId, LocalDate attendanceDate,
                                          String status, OffsetDateTime checkIn, OffsetDateTime checkOut,
                                          String notes, Long createdBy) {
        Record row = dsl.insertInto(table("employee_attendance"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("employee_id", Long.class), employeeId)
                .set(field("attendance_date", LocalDate.class), attendanceDate)
                .set(field("status", String.class), status)
                .set(field("check_in", OffsetDateTime.class), checkIn)
                .set(field("check_out", OffsetDateTime.class), checkOut)
                .set(field("notes", String.class), notes)
                .set(field("created_by", Long.class), createdBy)
                .set(field("updated_by", Long.class), createdBy)
                // returning() on a plain table renders no RETURNING clause (empty
                // table.fields()); return the id and reload the row.
                .returning(field("id", Long.class))
                .fetchOne();
        return row == null ? Optional.empty() : dsl.select()
                .from(table("employee_attendance"))
                .where(field("id", Long.class).eq(row.get(field("id", Long.class))))
                .fetchOptional(this::toRow);
    }

    private AttendanceRow toRow(Record record) {
        return new AttendanceRow(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("employee_id", Long.class),
                record.get("attendance_date", LocalDate.class),
                record.get("status", String.class),
                record.get("check_in", OffsetDateTime.class),
                record.get("check_out", OffsetDateTime.class),
                record.get("notes", String.class));
    }
}
