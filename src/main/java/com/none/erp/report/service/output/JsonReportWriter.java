package com.none.erp.report.service.output;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.report.domain.ReportFormat;
import com.none.erp.report.domain.ReportResult;
import com.none.erp.report.domain.ReportRow;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders a {@link ReportResult} as JSON with a stable envelope: the ordered
 * column names, the served page/size, and the rows as ordered objects keyed by
 * column name. Uses the application's shared {@link ObjectMapper} so date/time
 * and numeric types serialize consistently with the rest of the API.
 */
@Component
public class JsonReportWriter implements ReportOutputWriter {

    private final ObjectMapper objectMapper;

    public JsonReportWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public ReportFormat format() {
        return ReportFormat.JSON;
    }

    @Override
    public byte[] write(ReportResult result) {
        List<Map<String, Object>> rows = new ArrayList<>(result.rows().size());
        for (ReportRow row : result.rows()) {
            Map<String, Object> ordered = new LinkedHashMap<>();
            for (String column : result.columns()) {
                ordered.put(column, row.get(column));
            }
            rows.add(ordered);
        }
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("columns", result.columns());
        envelope.put("page", result.page());
        envelope.put("size", result.size());
        envelope.put("rowCount", result.rowCount());
        envelope.put("rows", rows);
        try {
            return objectMapper.writeValueAsBytes(envelope);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize report result to JSON", exception);
        }
    }

    /** Convenience for API responses that want the envelope as a UTF-8 string. */
    public String writeAsString(ReportResult result) {
        return new String(write(result), StandardCharsets.UTF_8);
    }
}
