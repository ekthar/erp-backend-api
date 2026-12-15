package com.none.erp.report.domain.catalog;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The immutable whitelist of everything a provider exposes: its read-model table,
 * the mandatory tenant (organization) column, the time-bucket field, and the maps
 * of dimensions and measures keyed by logical name. This catalog is the entire
 * surface the query builder is allowed to touch; anything not present here is
 * rejected.
 */
public final class FieldCatalog {

    private final String table;
    private final String organizationColumn;
    private final String timeBucketField;
    private final Map<String, DimensionField> dimensions;
    private final Map<String, MeasureField> measures;

    private FieldCatalog(Builder builder) {
        this.table = builder.table;
        this.organizationColumn = builder.organizationColumn;
        this.timeBucketField = builder.timeBucketField;
        this.dimensions = Map.copyOf(builder.dimensions);
        this.measures = Map.copyOf(builder.measures);
    }

    public String table() {
        return table;
    }

    public String organizationColumn() {
        return organizationColumn;
    }

    public String timeBucketField() {
        return timeBucketField;
    }

    public Optional<DimensionField> dimension(String name) {
        return Optional.ofNullable(dimensions.get(name));
    }

    public Optional<MeasureField> measure(String name) {
        return Optional.ofNullable(measures.get(name));
    }

    public List<String> dimensionNames() {
        return List.copyOf(dimensions.keySet());
    }

    public List<String> measureNames() {
        return List.copyOf(measures.keySet());
    }

    public boolean hasTimeBucketField() {
        return timeBucketField != null && !timeBucketField.isBlank();
    }

    public static Builder builder(String table, String organizationColumn) {
        return new Builder(table, organizationColumn);
    }

    public static final class Builder {
        private final String table;
        private final String organizationColumn;
        private String timeBucketField;
        private final Map<String, DimensionField> dimensions = new LinkedHashMap<>();
        private final Map<String, MeasureField> measures = new LinkedHashMap<>();

        private Builder(String table, String organizationColumn) {
            if (table == null || table.isBlank()) {
                throw new IllegalArgumentException("Catalog table must not be blank");
            }
            if (organizationColumn == null || organizationColumn.isBlank()) {
                throw new IllegalArgumentException("Catalog organization column must not be blank");
            }
            this.table = table;
            this.organizationColumn = organizationColumn;
        }

        public Builder timeBucketField(String field) {
            this.timeBucketField = field;
            return this;
        }

        public Builder dimension(DimensionField dimension) {
            this.dimensions.put(dimension.name(), dimension);
            return this;
        }

        public Builder dimension(String name, String column, Class<?> type) {
            return dimension(DimensionField.of(name, column, type));
        }

        public Builder measure(MeasureField measure) {
            this.measures.put(measure.name(), measure);
            return this;
        }

        public FieldCatalog build() {
            return new FieldCatalog(this);
        }
    }
}
