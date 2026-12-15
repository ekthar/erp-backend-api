package com.none.erp.report.domain;

import java.util.List;

/**
 * Runtime tweaks a caller may apply to a saved {@link ReportDefinition} at
 * execution time WITHOUT editing the stored definition: additional filters
 * (appended to the saved ones) and an optional pagination override. Kept small
 * and additive on purpose - overrides refine the saved report, they do not
 * rewrite its measures/dimensions/shape (which would bypass the author's intent).
 *
 * @param filters    extra filters appended to the saved definition's filters
 * @param pagination optional pagination replacing the saved definition's pagination
 */
public record ReportRuntimeOverrides(List<FilterSpec> filters, PaginationSpec pagination) {

    public ReportRuntimeOverrides {
        filters = filters == null ? List.of() : List.copyOf(filters);
    }

    public static ReportRuntimeOverrides none() {
        return new ReportRuntimeOverrides(List.of(), null);
    }

    public boolean isEmpty() {
        return filters.isEmpty() && pagination == null;
    }

    /**
     * Produce a new definition that merges these overrides onto {@code base}:
     * override filters are appended, and pagination (when supplied) replaces the
     * base pagination. All other facets of the saved definition are preserved.
     */
    public ReportDefinition applyTo(ReportDefinition base) {
        if (isEmpty()) {
            return base;
        }
        List<FilterSpec> mergedFilters = new java.util.ArrayList<>(base.filters());
        mergedFilters.addAll(filters);
        PaginationSpec effectivePagination = pagination != null ? pagination : base.pagination();
        return new ReportDefinition(
                base.dataSource(),
                base.measures(),
                base.dimensions(),
                mergedFilters,
                base.timeBucket(),
                base.sorts(),
                effectivePagination,
                base.having());
    }
}
