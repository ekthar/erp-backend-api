package com.none.erp.report.domain;

import java.util.List;

/**
 * An immutable, declarative report request. It names a data source (provider
 * logical name) and describes the shape of the report entirely as data: which
 * measures to aggregate, which dimensions to group by, which filters to apply,
 * an optional time bucket, sort, pagination and an optional HAVING threshold.
 *
 * <p>A {@code ReportDefinition} is untrusted input: it references fields by their
 * whitelisted logical names only. The query builder resolves every name through
 * the provider's field catalog and rejects anything not whitelisted, so no client
 * identifier ever reaches SQL text.
 *
 * @param dataSource  provider logical name
 * @param measures    aggregated measures (at least one required)
 * @param dimensions  group-by dimensions (may be empty)
 * @param filters     predicates (may be empty)
 * @param timeBucket  optional time bucketing directive
 * @param sorts       ordering directives (may be empty)
 * @param pagination  optional page request (defaults applied by the builder when null)
 * @param having      optional post-aggregation threshold
 */
public record ReportDefinition(
        String dataSource,
        List<MeasureSpec> measures,
        List<DimensionSpec> dimensions,
        List<FilterSpec> filters,
        TimeBucketSpec timeBucket,
        List<SortSpec> sorts,
        PaginationSpec pagination,
        HavingSpec having
) {

    public ReportDefinition {
        if (dataSource == null || dataSource.isBlank()) {
            throw new IllegalArgumentException("Report data source must not be blank");
        }
        measures = measures == null ? List.of() : List.copyOf(measures);
        dimensions = dimensions == null ? List.of() : List.copyOf(dimensions);
        filters = filters == null ? List.of() : List.copyOf(filters);
        sorts = sorts == null ? List.of() : List.copyOf(sorts);
    }

    public boolean hasTimeBucket() {
        return timeBucket != null;
    }

    /** Fluent builder for ergonomic construction in services and tests. */
    public static Builder builder(String dataSource) {
        return new Builder(dataSource);
    }

    public static final class Builder {
        private final String dataSource;
        private final java.util.List<MeasureSpec> measures = new java.util.ArrayList<>();
        private final java.util.List<DimensionSpec> dimensions = new java.util.ArrayList<>();
        private final java.util.List<FilterSpec> filters = new java.util.ArrayList<>();
        private final java.util.List<SortSpec> sorts = new java.util.ArrayList<>();
        private TimeBucketSpec timeBucket;
        private PaginationSpec pagination;
        private HavingSpec having;

        private Builder(String dataSource) {
            this.dataSource = dataSource;
        }

        public Builder measure(String field, Aggregation aggregation) {
            this.measures.add(new MeasureSpec(field, aggregation));
            return this;
        }

        public Builder measure(MeasureSpec measure) {
            this.measures.add(measure);
            return this;
        }

        public Builder dimension(String field) {
            this.dimensions.add(new DimensionSpec(field));
            return this;
        }

        public Builder filter(FilterSpec filter) {
            this.filters.add(filter);
            return this;
        }

        public Builder filter(String field, FilterOperator operator, Object... values) {
            this.filters.add(new FilterSpec(field, operator, values));
            return this;
        }

        public Builder timeBucket(TimeBucketGranularity granularity) {
            this.timeBucket = new TimeBucketSpec(granularity);
            return this;
        }

        public Builder timeBucket(String field, TimeBucketGranularity granularity) {
            this.timeBucket = new TimeBucketSpec(field, granularity);
            return this;
        }

        public Builder sort(String field, SortDirection direction) {
            this.sorts.add(new SortSpec(field, direction));
            return this;
        }

        public Builder pagination(int page, int size) {
            this.pagination = new PaginationSpec(page, size);
            return this;
        }

        public Builder having(HavingSpec having) {
            this.having = having;
            return this;
        }

        public ReportDefinition build() {
            return new ReportDefinition(dataSource, measures, dimensions, filters,
                    timeBucket, sorts, pagination, having);
        }
    }
}
