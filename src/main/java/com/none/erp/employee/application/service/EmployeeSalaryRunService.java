package com.none.erp.employee.application.service;

import com.none.erp.employee.application.dto.EmployeeDto;
import com.none.erp.employee.domain.model.SalaryRunStatus;
import com.none.erp.employee.domain.repository.SalaryRunRepository;
import com.none.erp.employee.domain.repository.SalaryRunRepository.SalaryRunRow;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Service
public class EmployeeSalaryRunService {

    private final SalaryRunRepository salaryRunRepository;

    public EmployeeSalaryRunService(SalaryRunRepository salaryRunRepository) {
        this.salaryRunRepository = salaryRunRepository;
    }

    @Transactional
    public EmployeeDto.SalaryRunResponse createSalaryRun(EmployeeDto.SalaryRunRequest request) {
        Long org = requiredOrg();
        if (request.periodEnd().isBefore(request.periodStart())) {
            throw new IllegalArgumentException("Salary period is invalid");
        }
        SalaryRunRow row = salaryRunRepository
                .insert(org, request.periodStart(), request.periodEnd(), request.totalAmount(), currentUser())
                .orElseThrow(() -> new IllegalStateException("Salary run was not created"));
        return salary(row);
    }

    @Transactional
    public EmployeeDto.SalaryRunResponse approveSalaryRun(Long id) {
        Long org = requiredOrg();
        SalaryRunRow row = salaryRunRepository
                .updateStatus(id, org, SalaryRunStatus.DRAFT.code(), SalaryRunStatus.APPROVED.code(), currentUser(), OffsetDateTime.now())
                .orElseThrow(() -> new IllegalArgumentException("Draft salary run was not found"));
        return salary(row);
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

    private EmployeeDto.SalaryRunResponse salary(SalaryRunRow row) {
        return new EmployeeDto.SalaryRunResponse(
                row.id(), row.organizationId(), row.periodStart(), row.periodEnd(), row.status(),
                row.totalAmount());
    }
}
