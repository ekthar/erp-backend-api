package com.none.erp.report.service.output;

import com.none.erp.report.domain.ReportFormat;
import com.none.erp.report.domain.ReportResult;

/**
 * Renders a generic {@link ReportResult} into a concrete output representation.
 * Each implementation is single-responsibility (one format) and consumes the
 * SAME result model, so every report - ad-hoc, saved or seeded - is exportable
 * in every format without a bespoke per-report serializer.
 *
 * <p>Adding a format = adding one writer bean; the {@code ReportOutputWriterFactory}
 * discovers it automatically and no caller changes.
 */
public interface ReportOutputWriter {

    /** The format this writer produces. */
    ReportFormat format();

    /**
     * Serialize the result into the writer's format.
     *
     * @param result the generic report result (columns + typed rows)
     * @return the encoded bytes (JSON/CSV as UTF-8 text, Excel as an XLSX workbook)
     */
    byte[] write(ReportResult result);
}
