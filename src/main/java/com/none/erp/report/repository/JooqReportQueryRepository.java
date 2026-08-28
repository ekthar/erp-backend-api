package com.none.erp.report.repository;

import com.none.erp.report.domain.ReportRow;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Result;
import org.jooq.Select;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * jOOQ implementation of {@link ReportQueryPort}. Executes the parameterized
 * select the query builder produced and maps each record into an ordered
 * {@link ReportRow} keyed by the SELECT column names. Mirrors the read-model
 * repository style: {@code DSLContext} + {@code @Transactional(readOnly = true)}.
 *
 * <p>This is the only class that physically runs a query against the EPIC-F
 * {@code reporting_*} read-model tables; the builder and all validation stay
 * unit-testable without those tables present.
 */
@Repository
public class JooqReportQueryRepository implements ReportQueryPort {

    private final DSLContext dsl;

    public JooqReportQueryRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReportRow> fetch(Select<?> query, List<String> columns) {
        Result<? extends Record> result = dsl.fetch(query);
        List<ReportRow> rows = new ArrayList<>(result.size());
        for (Record record : result) {
            Map<String, Object> values = new LinkedHashMap<>();
            for (String column : columns) {
                values.put(column, record.get(column));
            }
            rows.add(ReportRow.ordered(new LinkedHashMap<>(values)));
        }
        return rows;
    }
}
