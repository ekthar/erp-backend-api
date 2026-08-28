package com.none.erp.report.service.output;

import com.none.erp.report.domain.ReportFormat;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Selects the {@link ReportOutputWriter} for a requested {@link ReportFormat}.
 * Spring collects every writer bean into the injected list (the same
 * List-injection pattern the data-source registry uses), so registering a new
 * writer registers a new export format with zero factory changes.
 */
@Component
public class ReportOutputWriterFactory {

    private final Map<ReportFormat, ReportOutputWriter> writersByFormat;

    public ReportOutputWriterFactory(List<ReportOutputWriter> writers) {
        Map<ReportFormat, ReportOutputWriter> byFormat = new EnumMap<>(ReportFormat.class);
        for (ReportOutputWriter writer : writers) {
            ReportOutputWriter existing = byFormat.putIfAbsent(writer.format(), writer);
            if (existing != null) {
                throw new IllegalStateException(
                        "Duplicate report output writer for format " + writer.format());
            }
        }
        this.writersByFormat = Map.copyOf(byFormat);
    }

    /**
     * @throws IllegalArgumentException when no writer is registered for the format
     */
    public ReportOutputWriter writerFor(ReportFormat format) {
        ReportOutputWriter writer = writersByFormat.get(format);
        if (writer == null) {
            throw new IllegalArgumentException("No report output writer registered for format " + format);
        }
        return writer;
    }
}
