package com.none.erp.report.service.output;

import com.none.erp.report.domain.ReportFormat;
import com.none.erp.report.domain.ReportResult;
import com.none.erp.report.domain.ReportRow;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * Renders a {@link ReportResult} as RFC-4180 CSV: one header row of column names
 * followed by one row per result row, values emitted in column order. Fields that
 * contain a comma, quote or newline are quoted and embedded quotes are doubled.
 */
@Component
public class CsvReportWriter implements ReportOutputWriter {

    @Override
    public ReportFormat format() {
        return ReportFormat.CSV;
    }

    @Override
    public byte[] write(ReportResult result) {
        StringBuilder sb = new StringBuilder();
        appendRecord(sb, result.columns());
        for (ReportRow row : result.rows()) {
            StringBuilder line = new StringBuilder();
            boolean first = true;
            for (String column : result.columns()) {
                if (!first) {
                    line.append(',');
                }
                line.append(escape(row.get(column)));
                first = false;
            }
            sb.append(line).append("\r\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private void appendRecord(StringBuilder sb, Iterable<String> values) {
        boolean first = true;
        for (String value : values) {
            if (!first) {
                sb.append(',');
            }
            sb.append(escape(value));
            first = false;
        }
        sb.append("\r\n");
    }

    private String escape(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        boolean mustQuote = text.contains(",") || text.contains("\"")
                || text.contains("\n") || text.contains("\r");
        if (!mustQuote) {
            return text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
