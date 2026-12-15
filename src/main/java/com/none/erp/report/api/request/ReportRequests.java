package com.none.erp.report.api.request;

import com.none.erp.report.domain.Aggregation;
import com.none.erp.report.domain.FilterOperator;
import com.none.erp.report.domain.FilterSpec;
import com.none.erp.report.domain.HavingSpec;
import com.none.erp.report.domain.MeasureSpec;
import com.none.erp.report.domain.PaginationSpec;
import com.none.erp.report.domain.ReportDefinition;
import com.none.erp.report.domain.ReportRuntimeOverrides;
import com.none.erp.report.domain.SortDirection;
import com.none.erp.report.domain.TimeBucketGranularity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

/**
 * Jakarta-validated request records for the report API. Grouped in a holder so
 * the whole request surface lives in one place. These records are the untrusted
 * transport shape; each {@code toDomain()} maps to the immutable engine records,
 * and every logical field name is still resolved through the provider whitelist
 * by the query builder (no identifier reaches SQL from here).
 */
public final class ReportRequests {

    private ReportRequests() {
    }

    /** A declarative report definition supplied by a client (ad-hoc run or CRUD body). */
    public record DefinitionRequest(
            @NotBlank String dataSource,
            @NotEmpty @Valid List<MeasureRequest> measures,
            @Valid List<DimensionRequest> dimensions,
            @Valid List<FilterRequest> filters,
            @Valid TimeBucketRequest timeBucket,
            @Valid List<SortRequest> sorts,
            @Valid PaginationRequest pagination,
            @Valid HavingRequest having
    ) {
        public ReportDefinition toDomain() {
            ReportDefinition.Builder builder = ReportDefinition.builder(dataSource);
            measures.forEach(m -> builder.measure(new MeasureSpec(m.field(), m.aggregation(), m.alias())));
            if (dimensions != null) {
                dimensions.forEach(d -> builder.dimension(d.field()));
            }
            if (filters != null) {
                filters.forEach(f -> builder.filter(new FilterSpec(f.field(), f.operator(), f.values())));
            }
            if (timeBucket != null) {
                builder.timeBucket(timeBucket.field(), timeBucket.granularity());
            }
            if (sorts != null) {
                sorts.forEach(s -> builder.sort(s.field(), s.direction()));
            }
            if (pagination != null) {
                builder.pagination(pagination.page(), pagination.size());
            }
            if (having != null) {
                builder.having(new HavingSpec(having.field(), having.aggregation(),
                        having.operator(), having.threshold()));
            }
            return builder.build();
        }
    }

    public record MeasureRequest(
            @NotBlank String field,
            @NotNull Aggregation aggregation,
            String alias
    ) {
    }

    public record DimensionRequest(@NotBlank String field) {
    }

    public record FilterRequest(
            @NotBlank String field,
            @NotNull FilterOperator operator,
            List<Object> values
    ) {
    }

    public record TimeBucketRequest(
            String field,
            @NotNull TimeBucketGranularity granularity
    ) {
    }

    public record SortRequest(
            @NotBlank String field,
            @NotNull SortDirection direction
    ) {
    }

    public record PaginationRequest(
            @Min(0) int page,
            @Min(1) int size
    ) {
    }

    public record HavingRequest(
            @NotBlank String field,
            @NotNull Aggregation aggregation,
            @NotNull FilterOperator operator,
            @NotNull BigDecimal threshold
    ) {
    }

    /** Create a saved definition. */
    public record CreateDefinitionRequest(
            @NotBlank String name,
            String visibility,
            String scheduleCron,
            @NotNull @Valid DefinitionRequest definition
    ) {
    }

    /** Update a saved definition (optimistic locking via {@code version}). */
    public record UpdateDefinitionRequest(
            @NotBlank String name,
            String visibility,
            String scheduleCron,
            @NotNull Long version,
            @NotNull @Valid DefinitionRequest definition
    ) {
    }

    /** Runtime overrides when running a saved definition by id. */
    public record RunSavedRequest(
            @Valid List<FilterRequest> filters,
            @Valid PaginationRequest pagination
    ) {
        public ReportRuntimeOverrides toDomain() {
            List<FilterSpec> filterSpecs = filters == null ? List.of()
                    : filters.stream()
                    .map(f -> new FilterSpec(f.field(), f.operator(), f.values()))
                    .toList();
            PaginationSpec paginationSpec = pagination == null ? null
                    : new PaginationSpec(pagination.page(), pagination.size());
            return new ReportRuntimeOverrides(filterSpecs, paginationSpec);
        }
    }
}
