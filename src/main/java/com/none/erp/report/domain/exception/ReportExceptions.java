package com.none.erp.report.domain.exception;

/**
 * Typed exceptions raised by the report engine. Grouped in a holder class so a
 * single per-module {@code @RestControllerAdvice} can map each to a stable HTTP
 * status via the shared error envelope.
 *
 * <p>Status mapping (see {@code ReportExceptionHandler}):
 * <ul>
 *   <li>Validation / whitelist violations -&gt; 400</li>
 *   <li>Forbidden -&gt; 403</li>
 *   <li>Not found -&gt; 404</li>
 *   <li>Version conflict -&gt; 409</li>
 * </ul>
 */
public final class ReportExceptions {

    private ReportExceptions() {
    }

    /** Base type for all report-engine validation problems (mapped to 400). */
    public static class ReportValidationException extends RuntimeException {
        public ReportValidationException(String message) {
            super(message);
        }
    }

    /** The requested data source logical name is not registered. */
    public static class UnknownDataSource extends ReportValidationException {
        public UnknownDataSource(String logicalName) {
            super("Unknown report data source: " + logicalName);
        }
    }

    /** A referenced dimension/measure/filter/sort/time field is not whitelisted. */
    public static class UnknownField extends ReportValidationException {
        public UnknownField(String dataSource, String field) {
            super("Field '" + field + "' is not whitelisted for data source '" + dataSource + "'");
        }
    }

    /** A field is whitelisted but used in an invalid role (e.g. not filterable/sortable). */
    public static class InvalidField extends ReportValidationException {
        public InvalidField(String message) {
            super(message);
        }
    }

    /** An aggregation was requested that the measure does not allow. */
    public static class DisallowedAggregation extends ReportValidationException {
        public DisallowedAggregation(String measure, String aggregation) {
            super("Aggregation '" + aggregation + "' is not allowed for measure '" + measure + "'");
        }
    }

    /** A filter was structurally invalid (wrong argument count, missing values, etc.). */
    public static class InvalidFilter extends ReportValidationException {
        public InvalidFilter(String message) {
            super(message);
        }
    }

    /** The requested page size or projected row count exceeds the configured cap. */
    public static class PageSizeExceeded extends ReportValidationException {
        public PageSizeExceeded(String message) {
            super(message);
        }
    }

    /** The report definition itself was malformed (no measures, missing data source, ...). */
    public static class InvalidDefinition extends ReportValidationException {
        public InvalidDefinition(String message) {
            super(message);
        }
    }

    /** The caller is not permitted to run/read the report (mapped to 403). */
    public static class ReportAccessDenied extends RuntimeException {
        public ReportAccessDenied(String message) {
            super(message);
        }
    }

    /** A saved report definition was not found (mapped to 404, used by FEAT-G-002). */
    public static class DefinitionNotFound extends RuntimeException {
        public DefinitionNotFound(Object identifier) {
            super("Report definition not found: " + identifier);
        }
    }

    /** Optimistic-lock conflict on a saved definition (mapped to 409, used by FEAT-G-002). */
    public static class VersionConflict extends RuntimeException {
        public VersionConflict(String message) {
            super(message);
        }
    }
}
