package com.none.erp.report.domain;

import java.util.List;

/**
 * The outcome of executing a report: the ordered output columns, the rows, and
 * the pagination echo. Immutable.
 *
 * @param columns ordered output column names (dimensions, time bucket, measures)
 * @param rows    result rows
 * @param page    zero-based page index served
 * @param size    page size served
 */
public record ReportResult(List<String> columns, List<ReportRow> rows, int page, int size) {

    public ReportResult {
        columns = columns == null ? List.of() : List.copyOf(columns);
        rows = rows == null ? List.of() : List.copyOf(rows);
    }

    public int rowCount() {
        return rows.size();
    }
}
