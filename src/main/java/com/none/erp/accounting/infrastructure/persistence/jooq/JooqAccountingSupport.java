package com.none.erp.accounting.infrastructure.persistence.jooq;

import org.jooq.Record;
import org.springframework.dao.DataAccessException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;

final class JooqAccountingSupport {

    private JooqAccountingSupport() {
    }

    static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    static boolean isUniqueViolation(DataAccessException ex) {
        SQLException sql = findSqlException(ex);
        return sql != null && "23505".equals(sql.getSQLState());
    }

    static SQLException findSqlException(Throwable throwable) {
        Throwable current = throwable;
        while (current != null && !(current instanceof SQLException)) {
            current = current.getCause();
        }
        return current instanceof SQLException sql ? sql : null;
    }

    static Long recordLong(Record row, String columnName) {
        return row.get(columnName, Long.class);
    }
}
