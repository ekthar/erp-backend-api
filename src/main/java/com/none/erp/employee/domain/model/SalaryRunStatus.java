package com.none.erp.employee.domain.model;

import com.none.erp.shared.domain.status.TransitionableStatus;

import java.util.Locale;

/**
 * Lifecycle status for a salary run. The service only drives {@code DRAFT -> APPROVED}
 * today; the remaining constants complete the schema vocabulary. {@link #code()} equals
 * {@code name()} so persisted values stay byte-stable.
 */
public enum SalaryRunStatus implements TransitionableStatus<SalaryRunStatus> {

    DRAFT,
    APPROVED,
    POSTED,
    CANCELLED,
    PROCESSED,
    PAID;

    @Override
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static SalaryRunStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Salary run status code must not be null");
        }
        return SalaryRunStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }

    @Override
    public boolean canTransitionTo(SalaryRunStatus next) {
        return this == DRAFT && next == APPROVED;
    }

    @Override
    public boolean isTerminal() {
        return this == APPROVED;
    }
}
