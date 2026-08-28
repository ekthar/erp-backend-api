package com.none.erp.report.repository;

import com.none.erp.report.domain.ReportRow;
import org.jooq.Select;

import java.util.List;

/**
 * Execution boundary for a built report query. The query builder produces a
 * fully-formed, parameterized jOOQ {@link Select}; this port runs it and maps the
 * result into generic {@link ReportRow}s.
 *
 * <p>Isolating execution behind this port lets unit tests mock the database
 * boundary and assert on the built query (rendered SQL / captured object) without
 * the EPIC-F {@code reporting_*} tables physically present. The real execution
 * against Postgres is validated in CI once EPIC-F merges.
 */
public interface ReportQueryPort {

    /**
     * Execute a built report query and return the rows in SELECT column order.
     *
     * @param query   the parameterized select produced by the query builder
     * @param columns ordered output column names (drives row key ordering)
     * @return the result rows
     */
    List<ReportRow> fetch(Select<?> query, List<String> columns);
}
