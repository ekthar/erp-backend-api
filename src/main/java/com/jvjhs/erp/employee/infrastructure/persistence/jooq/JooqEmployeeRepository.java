package com.jvjhs.erp.employee.infrastructure.persistence.jooq;

import com.jvjhs.erp.employee.domain.model.Employee;
import com.jvjhs.erp.employee.domain.repository.EmployeeRepository;
import com.jvjhs.erp.payment.application.dto.PaymentDto;
import com.jvjhs.erp.payment.domain.model.Refund;
import com.jvjhs.erp.shared.application.dto.ResponseDto;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqEmployeeRepository implements EmployeeRepository {

    private final DSLContext dsl;

    public JooqEmployeeRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<Employee> findByIdAndOrganizationId(Long id, Long organizationId) {
        Condition condition = field("id").eq(id);
        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }
        return dsl.selectFrom(table("employees"))
                .where(condition)
                .fetchOptional()
                .map(this::mapRecordToEmployee);
    }

    @Override
    public Optional<Employee> findByEmployeeCodeAndOrganizationId(String employeeCode, Long organizationId) {
        return dsl.selectFrom(table("employees"))
                .where(field("employee_code", String.class).eq(employeeCode))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional()
                .map(this::mapRecordToEmployee);
    }

    @Override
    public ResponseDto.PageResult<Employee> findAllByOrganizationId(Long organizationId, String search, int limit, int offset) {
        Condition condition = DSL.noCondition();

        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }

        if (search != null && !search.trim().isEmpty()) {
            String searchPattern = "%" + search.trim() + "%";
            condition = condition.and(
                    field("employee_code", String.class).likeIgnoreCase(searchPattern)
                            .or(field("name", String.class).likeIgnoreCase(searchPattern))
                            .or(field("phone", String.class).likeIgnoreCase(searchPattern))
                            .or(field("designation", String.class).likeIgnoreCase(searchPattern))
            );
        }
        List<Employee> content = dsl.selectFrom(table("employees"))
                .where(condition)
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch(this::mapRecordToEmployee);
        long totalElements = dsl.fetchCount(
                dsl.select(field("id")).from(table("employees")).where(condition)
        );
        return new ResponseDto.PageResult<>(content, totalElements);
    }

    @Override
    public long countByOrganizationId(Long organizationId) {
        Long count = dsl.selectCount()
                .from(table("employees"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public boolean existsByEmployeeCodeAndOrganizationId(String employeeCode, Long organizationId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("employees"))
                        .where(field("employee_code", String.class).eq(employeeCode))
                        .and(field("organization_id", Long.class).eq(organizationId))
        );
    }

    @Override
    public Employee save(Employee employee) {
        if (employee.getId() == null) {
            Record resultRecord = dsl.insertInto(table("employees"))
                    .set(field("organization_id", Long.class), employee.getOrganizationId())
                    .set(field("employee_code", String.class), employee.getEmployeeCode())
                    .set(field("name", String.class), employee.getName())
                    .set(field("phone", String.class), employee.getPhone())
                    .set(field("designation", String.class), employee.getDesignation())
                    .set(field("is_active", Boolean.class), employee.isActive())
                    .set(field("created_at", OffsetDateTime.class), employee.getCreatedAt())
                    .set(field("updated_at", OffsetDateTime.class), employee.getUpdatedAt())
                    .returning(field("id", Long.class))
                    .fetchOne();

            if (resultRecord == null || resultRecord.get("id", Long.class) == null) {
                throw new IllegalStateException("Failed to insert employee record into database.");
            }

            Long generatedId = resultRecord.get("id", Long.class);

            return new Employee(
                    generatedId,
                    employee.getOrganizationId(),
                    employee.getEmployeeCode(),
                    employee.getName(),
                    employee.getPhone(),
                    employee.getDesignation(),
                    employee.isActive(),
                    employee.getCreatedAt(),
                    employee.getUpdatedAt()
            );
        } else {
            int rowsUpdated = dsl.update(table("employees"))
                    .set(field("name", String.class), employee.getName())
                    .set(field("phone", String.class), employee.getPhone())
                    .set(field("designation", String.class), employee.getDesignation())
                    .set(field("is_active", Boolean.class), employee.isActive())
                    .set(field("updated_at", OffsetDateTime.class), employee.getUpdatedAt())
                    .where(field("id", Long.class).eq(employee.getId()))
                    .and(field("organization_id", Long.class).eq(employee.getOrganizationId()))
                    .execute();

            if (rowsUpdated == 0) {
                throw new IllegalArgumentException("Employee update failed. Record not found for ID: " + employee.getId());
            }

            return employee;
        }
    }

    @Override
    public boolean deleteByIdAndOrganizationId(Long id, Long organizationId) {
        Condition condition = field("id").eq(id);
        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }
        return dsl.deleteFrom(table("employees"))
                .where(condition)
                .execute() > 0;
    }

    private Employee mapRecordToEmployee(Record r) {
        return new Employee(
                r.get("id", Long.class),
                r.get("organization_id", Long.class),
                r.get("employee_code", String.class),
                r.get("name", String.class),
                r.get("phone", String.class),
                r.get("designation", String.class),
                r.get("is_active", Boolean.class),
                r.get("created_at", OffsetDateTime.class),
                r.get("updated_at", OffsetDateTime.class)
        );
    }
}