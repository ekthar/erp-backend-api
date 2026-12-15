package com.none.erp.report.api.response;

import com.none.erp.report.domain.Aggregation;
import com.none.erp.report.domain.ReportResult;
import com.none.erp.report.domain.ReportRow;
import com.none.erp.report.domain.SavedReportDefinition;
import com.none.erp.report.domain.catalog.DimensionField;
import com.none.erp.report.domain.catalog.FieldCatalog;
import com.none.erp.report.domain.catalog.MeasureField;
import com.none.erp.report.service.ReportDataSourceProvider;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Response records for the report API, grouped in a holder. All are immutable
 * records built from the domain model; no entity is exposed directly.
 */
public final class ReportResponses {

    private ReportResponses() {
    }

    /** A generic tabular report result: ordered columns + row objects + paging echo. */
    public record ReportResultResponse(
            List<String> columns,
            List<Map<String, Object>> rows,
            int page,
            int size,
            int rowCount
    ) {
        public static ReportResultResponse from(ReportResult result) {
            List<Map<String, Object>> rows = result.rows().stream()
                    .map(row -> orderedRow(result.columns(), row))
                    .toList();
            return new ReportResultResponse(result.columns(), rows,
                    result.page(), result.size(), result.rowCount());
        }

        private static Map<String, Object> orderedRow(List<String> columns, ReportRow row) {
            Map<String, Object> ordered = new LinkedHashMap<>();
            for (String column : columns) {
                ordered.put(column, row.get(column));
            }
            return ordered;
        }
    }

    /** A saved definition rendered for the API (audit + version exposed for CRUD). */
    public record DefinitionResponse(
            Long id,
            Long organizationId,
            String name,
            String dataSource,
            String visibility,
            String scheduleCron,
            Long createdBy,
            Long updatedBy,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            long version
    ) {
        public static DefinitionResponse from(SavedReportDefinition saved) {
            return new DefinitionResponse(
                    saved.id(), saved.organizationId(), saved.name(), saved.dataSource(),
                    saved.visibility().code(), saved.scheduleCron(),
                    saved.createdBy(), saved.updatedBy(),
                    saved.createdAt(), saved.updatedAt(), saved.version());
        }
    }

    /** A page of saved definitions with pagination metadata. */
    public record DefinitionPageResponse(
            List<DefinitionResponse> content,
            int page,
            int size,
            long totalElements
    ) {
    }

    /** A data source and its full whitelisted field catalog, for the UI builder. */
    public record DataSourceResponse(
            String dataSource,
            String table,
            String timeBucketField,
            List<DimensionCatalogEntry> dimensions,
            List<MeasureCatalogEntry> measures
    ) {
        public static DataSourceResponse from(ReportDataSourceProvider provider) {
            FieldCatalog catalog = provider.catalog();
            List<DimensionCatalogEntry> dims = catalog.dimensionNames().stream()
                    .map(name -> DimensionCatalogEntry.from(catalog.dimension(name).orElseThrow()))
                    .toList();
            List<MeasureCatalogEntry> measures = catalog.measureNames().stream()
                    .map(name -> MeasureCatalogEntry.from(catalog.measure(name).orElseThrow()))
                    .toList();
            return new DataSourceResponse(provider.logicalName(), catalog.table(),
                    catalog.timeBucketField(), dims, measures);
        }
    }

    public record DimensionCatalogEntry(String name, String type, boolean filterable, boolean sortable) {
        public static DimensionCatalogEntry from(DimensionField field) {
            return new DimensionCatalogEntry(field.name(), field.type().getSimpleName(),
                    field.filterable(), field.sortable());
        }
    }

    public record MeasureCatalogEntry(String name, String type, List<String> allowedAggregations) {
        public static MeasureCatalogEntry from(MeasureField field) {
            List<String> aggregations = field.allowedAggregations().stream()
                    .map(Aggregation::code)
                    .sorted()
                    .toList();
            return new MeasureCatalogEntry(field.name(), field.type().getSimpleName(), aggregations);
        }
    }
}
