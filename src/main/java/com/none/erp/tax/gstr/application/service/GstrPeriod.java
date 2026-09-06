package com.none.erp.tax.gstr.application.service;

import java.time.LocalDate;

/** Period helpers shared by the GSTR services. */
final class GstrPeriod {

    private GstrPeriod() {}

    static void validate(int month, int year) {
        if (month < 1 || month > 12) {
            throw new com.none.erp.tax.gstr.domain.exception.GstrExceptions.ValidationFailed(
                    "month must be between 1 and 12, got: " + month);
        }
        if (year < 2000 || year > 2100) {
            throw new com.none.erp.tax.gstr.domain.exception.GstrExceptions.ValidationFailed(
                    "year must be between 2000 and 2100, got: " + year);
        }
    }

    static LocalDate from(int month, int year) {
        validate(month, year);
        return LocalDate.of(year, month, 1);
    }

    static LocalDate to(int month, int year) {
        LocalDate from = from(month, year);
        return from.withDayOfMonth(from.lengthOfMonth());
    }
}
