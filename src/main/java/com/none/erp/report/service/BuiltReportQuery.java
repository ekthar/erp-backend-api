package com.none.erp.report.service;

import org.jooq.Select;

import java.util.List;

/**
 * The output of {@link ReportQueryBuilder}: a parameterized jOOQ select plus the
 * ordered output column names and the effective page/size. Immutable.
 *
 * @param select  the parameterized, whitelist-validated query
 * @param columns ordered output columns (dimensions, time bucket, measure aliases)
 * @param page    effective zero-based page index
 * @param size    effective page size
 */
public record BuiltReportQuery(Select<?> select, List<String> columns, int page, int size) {

    public BuiltReportQuery {
        if (select == null) {
            throw new IllegalArgumentException("Built query select must not be null");
        }
        columns = columns == null ? List.of() : List.copyOf(columns);
    }
}
