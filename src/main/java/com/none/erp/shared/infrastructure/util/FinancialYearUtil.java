package com.none.erp.shared.infrastructure.util;

import java.time.LocalDate;

public final class FinancialYearUtil {

    private FinancialYearUtil() {
    }

    public static String financialYear(LocalDate date) {
        int startYear = date.getMonthValue() >= 4 ? date.getYear() : date.getYear() - 1;
        return startYear + "-" + String.valueOf(startYear + 1).substring(2);
    }

    public static LocalDate financialYearStart(LocalDate date) {
        return date.getMonthValue() >= 4
                ? LocalDate.of(date.getYear(), 4, 1)
                : LocalDate.of(date.getYear() - 1, 4, 1);
    }
}
