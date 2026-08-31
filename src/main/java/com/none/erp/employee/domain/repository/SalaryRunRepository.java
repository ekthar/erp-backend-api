package com.none.erp.employee.domain.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;

public interface SalaryRunRepository {

    record SalaryRunRow(
            Long id,
            Long organizationId,
            LocalDate periodStart,
            LocalDate periodEnd,
            String status,
            BigDecimal totalAmount
    ) {
    }

    Optional<SalaryRunRow> insert(
            Long organizationId,
            LocalDate periodStart,
            LocalDate periodEnd,
            BigDecimal totalAmount,
            Long createdBy
    );

    Optional<SalaryRunRow> updateStatus(
            Long id,
            Long organizationId,
            String expectedStatus,
            String newStatus,
            Long approvedBy,
            OffsetDateTime updatedAt
    );
}
