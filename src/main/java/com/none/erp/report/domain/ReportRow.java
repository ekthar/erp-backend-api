package com.none.erp.report.domain;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A single result row as an ordered map of output column name to value. Kept
 * generic so the engine returns any provider/definition combination without a
 * bespoke DTO per report.
 *
 * @param values ordered column -&gt; value map (insertion order = SELECT order)
 */
public record ReportRow(Map<String, Object> values) {

    public ReportRow {
        values = values == null ? Map.of() : Map.copyOf(values);
    }

    public Object get(String column) {
        return values.get(column);
    }

    /** Preserves column ordering; convenience factory from an ordered map. */
    public static ReportRow ordered(LinkedHashMap<String, Object> ordered) {
        return new ReportRow(ordered);
    }
}
