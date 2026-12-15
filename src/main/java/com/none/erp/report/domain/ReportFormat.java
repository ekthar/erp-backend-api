package com.none.erp.report.domain;

/**
 * Output formats a {@link ReportResult} can be rendered into. Each value maps to
 * exactly one {@code ReportOutputWriter} (selected by the writer factory) and
 * carries the HTTP content type and file extension used when exporting.
 *
 * <p>Adding a new format is additive: introduce a value here plus a matching
 * single-responsibility writer bean; no caller changes.
 */
public enum ReportFormat {
    JSON("application/json", "json"),
    CSV("text/csv", "csv"),
    EXCEL("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx");

    private final String contentType;
    private final String fileExtension;

    ReportFormat(String contentType, String fileExtension) {
        this.contentType = contentType;
        this.fileExtension = fileExtension;
    }

    public String contentType() {
        return contentType;
    }

    public String fileExtension() {
        return fileExtension;
    }

    public String code() {
        return name();
    }

    public static ReportFormat fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Report format code must not be null");
        }
        for (ReportFormat value : values()) {
            if (value.code().equalsIgnoreCase(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown report format: " + code);
    }
}
