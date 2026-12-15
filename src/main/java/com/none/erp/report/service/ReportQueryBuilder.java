package com.none.erp.report.service;

import com.none.erp.shared.domain.security.DataScopeType;
import com.none.erp.report.domain.Aggregation;
import com.none.erp.report.domain.DimensionSpec;
import com.none.erp.report.domain.FilterOperator;
import com.none.erp.report.domain.FilterSpec;
import com.none.erp.report.domain.HavingSpec;
import com.none.erp.report.domain.MeasureSpec;
import com.none.erp.report.domain.PaginationSpec;
import com.none.erp.report.domain.ReportDefinition;
import com.none.erp.report.domain.SortSpec;
import com.none.erp.report.domain.TimeBucketSpec;
import com.none.erp.report.domain.catalog.DimensionField;
import com.none.erp.report.domain.catalog.FieldCatalog;
import com.none.erp.report.domain.catalog.MeasureField;
import com.none.erp.report.domain.exception.ReportExceptions;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.security.DataScopeEvaluator;
import org.jooq.AggregateFunction;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.GroupField;
import org.jooq.SelectField;
import org.jooq.SortField;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The security crown jewel of the report engine: it turns an untrusted, declarative
 * {@link ReportDefinition} into a fully parameterized jOOQ query using ONLY the
 * columns a provider explicitly whitelisted.
 *
 * <p>Hard guarantees (all input is treated as hostile):
 * <ul>
 *   <li>Every dimension / measure / filter / sort / time field must resolve through
 *       the provider {@link FieldCatalog} or a typed 400-mapped exception is thrown.
 *       Client-supplied strings are NEVER interpolated into SQL - only the
 *       author-controlled resolved column names reach {@code DSL.field}.</li>
 *   <li>A measure's aggregation must be in that measure's allowed set.</li>
 *   <li>{@code organization_id} scoping is ALWAYS injected for non-superadmins, and
 *       {@link DataScopeEvaluator} is applied consistently with the codebase.</li>
 *   <li>Filter/HAVING values are bind parameters only, never SQL text.</li>
 *   <li>Page size and projected row count are capped by configuration.</li>
 * </ul>
 */
@Component
public class ReportQueryBuilder {

    private final DSLContext dsl;
    private final DataScopeEvaluator dataScopeEvaluator;
    private final ReportEngineProperties properties;

    public ReportQueryBuilder(DSLContext dsl,
                              DataScopeEvaluator dataScopeEvaluator,
                              ReportEngineProperties properties) {
        this.dsl = dsl;
        this.dataScopeEvaluator = dataScopeEvaluator;
        this.properties = properties;
    }

    /**
     * Build a parameterized query for the given definition against its provider.
     *
     * @throws ReportExceptions.ReportValidationException (400) on any whitelist / structural violation
     */
    public BuiltReportQuery build(ReportDefinition definition, FieldCatalog catalog) {
        if (definition.measures().isEmpty()) {
            throw new ReportExceptions.InvalidDefinition("A report must request at least one measure");
        }

        Table<?> table = DSL.table(DSL.name(catalog.table()));

        List<String> columns = new ArrayList<>();
        List<SelectField<?>> selects = new ArrayList<>();
        List<GroupField> groupBy = new ArrayList<>();
        // Track selectable expressions by output column so sort can reference them.
        Map<String, Field<?>> selectableByColumn = new LinkedHashMap<>();

        buildDimensions(definition, catalog, columns, selects, groupBy, selectableByColumn);
        buildTimeBucket(definition, catalog, columns, selects, groupBy, selectableByColumn);
        Map<String, AggregateFunction<?>> measureAggregates =
                buildMeasures(definition, catalog, columns, selects, selectableByColumn);

        Condition where = buildWhereClause(definition, catalog);
        Condition having = buildHavingClause(definition, catalog);
        List<SortField<?>> orderBy = buildSort(definition, catalog, selectableByColumn);

        PaginationSpec pagination = resolvePagination(definition);

        var step = dsl.select(selects).from(table).where(where);
        var grouped = groupBy.isEmpty() ? step : step.groupBy(groupBy);
        var withHaving = (having == null) ? grouped : grouped.having(having);
        var ordered = orderBy.isEmpty() ? withHaving : withHaving.orderBy(orderBy);
        var paged = ordered.limit(pagination.size()).offset(pagination.offset());

        return new BuiltReportQuery(paged, List.copyOf(columns), pagination.page(), pagination.size());
    }

    // ------------------------------------------------------------------
    // Dimensions
    // ------------------------------------------------------------------

    private void buildDimensions(ReportDefinition definition,
                                 FieldCatalog catalog,
                                 List<String> columns,
                                 List<SelectField<?>> selects,
                                 List<GroupField> groupBy,
                                 Map<String, Field<?>> selectableByColumn) {
        for (DimensionSpec dimension : definition.dimensions()) {
            DimensionField field = catalog.dimension(dimension.field())
                    .orElseThrow(() -> new ReportExceptions.UnknownField(definition.dataSource(), dimension.field()));
            Field<?> column = column(field.column(), field.type()).as(field.name());
            columns.add(field.name());
            selects.add(column);
            groupBy.add(column(field.column(), field.type()));
            selectableByColumn.put(field.name(), column);
        }
    }

    // ------------------------------------------------------------------
    // Time bucket (date_trunc on the provider time field)
    // ------------------------------------------------------------------

    private void buildTimeBucket(ReportDefinition definition,
                                 FieldCatalog catalog,
                                 List<String> columns,
                                 List<SelectField<?>> selects,
                                 List<GroupField> groupBy,
                                 Map<String, Field<?>> selectableByColumn) {
        TimeBucketSpec spec = definition.timeBucket();
        if (spec == null) {
            return;
        }
        String requestedField = spec.field() != null ? spec.field() : catalog.timeBucketField();
        if (requestedField == null || requestedField.isBlank()) {
            throw new ReportExceptions.InvalidField(
                    "Data source '" + definition.dataSource() + "' does not declare a time-bucket field");
        }
        DimensionField timeField = catalog.dimension(requestedField)
                .orElseThrow(() -> new ReportExceptions.UnknownField(definition.dataSource(), requestedField));

        // date_trunc('<constant granularity>', <resolved column>) - the date part is a
        // fixed enum-supplied literal, never client input; the column is provider-resolved.
        Field<?> bucket = DSL.field(
                "date_trunc({0}, {1})",
                timeField.type(),
                DSL.inline(spec.granularity().datePart()),
                column(timeField.column(), timeField.type())
        );
        String alias = "time_bucket";
        Field<?> aliased = bucket.as(alias);
        columns.add(alias);
        selects.add(aliased);
        groupBy.add(bucket);
        selectableByColumn.put(alias, aliased);
    }

    // ------------------------------------------------------------------
    // Measures
    // ------------------------------------------------------------------

    private Map<String, AggregateFunction<?>> buildMeasures(ReportDefinition definition,
                                                            FieldCatalog catalog,
                                                            List<String> columns,
                                                            List<SelectField<?>> selects,
                                                            Map<String, Field<?>> selectableByColumn) {
        Map<String, AggregateFunction<?>> aggregates = new LinkedHashMap<>();
        for (MeasureSpec measure : definition.measures()) {
            MeasureField field = catalog.measure(measure.field())
                    .orElseThrow(() -> new ReportExceptions.UnknownField(definition.dataSource(), measure.field()));
            if (!field.allows(measure.aggregation())) {
                throw new ReportExceptions.DisallowedAggregation(measure.field(), measure.aggregation().code());
            }
            AggregateFunction<?> aggregate = aggregate(measure.aggregation(), column(field.column(), field.type()));
            String alias = measure.resolvedAlias();
            columns.add(alias);
            selects.add(aggregate.as(alias));
            selectableByColumn.put(alias, aggregate.as(alias));
            aggregates.put(alias, aggregate);
        }
        return aggregates;
    }

    private AggregateFunction<?> aggregate(Aggregation aggregation, Field<?> column) {
        return switch (aggregation) {
            case SUM -> DSL.sum(column.cast(java.math.BigDecimal.class));
            case AVG -> DSL.avg(column.cast(java.math.BigDecimal.class));
            case COUNT -> DSL.count(column);
            case MIN -> DSL.min(column);
            case MAX -> DSL.max(column);
        };
    }

    // ------------------------------------------------------------------
    // WHERE: mandatory tenant scope + data-scope + client filters
    // ------------------------------------------------------------------

    private Condition buildWhereClause(ReportDefinition definition, FieldCatalog catalog) {
        Condition condition = DSL.noCondition();

        // (1) Mandatory tenant isolation. For a non-superadmin the effective org is
        // always injected; a superadmin (null) intentionally reads cross-tenant.
        Field<Long> orgColumn = DSL.field(DSL.name(catalog.organizationColumn()), Long.class);
        Long effectiveOrg = CurrentUserContext.getEffectiveOrganizationId();
        if (effectiveOrg != null) {
            condition = condition.and(orgColumn.eq(effectiveOrg));
        }

        // (2) Codebase-consistent data-scope condition (org + store level).
        Field<Long> storeColumn = catalog.dimension("store_id")
                .map(dim -> DSL.field(DSL.name(dim.column()), Long.class))
                .orElse(null);
        Condition scope = dataScopeEvaluator.buildCondition(
                orgColumn, storeColumn, null, null, DataScopeType.ORGANIZATION);
        condition = condition.and(scope);

        // (3) Client filters - whitelisted field + parameterized values only.
        for (FilterSpec filter : definition.filters()) {
            condition = condition.and(buildFilterCondition(definition, catalog, filter));
        }
        return condition;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Condition buildFilterCondition(ReportDefinition definition, FieldCatalog catalog, FilterSpec filter) {
        DimensionField field = catalog.dimension(filter.field())
                .orElseThrow(() -> new ReportExceptions.UnknownField(definition.dataSource(), filter.field()));
        if (!field.filterable()) {
            throw new ReportExceptions.InvalidField(
                    "Field '" + filter.field() + "' is not filterable for data source '" + definition.dataSource() + "'");
        }
        Field column = column(field.column(), field.type());
        List<Object> values = filter.values();
        FilterOperator operator = filter.operator();
        validateArity(filter, operator, values);

        return switch (operator) {
            case EQ -> column.eq(values.get(0));
            case NEQ -> column.ne(values.get(0));
            case GT -> column.gt(values.get(0));
            case GTE -> column.ge(values.get(0));
            case LT -> column.lt(values.get(0));
            case LTE -> column.le(values.get(0));
            case IN -> column.in(values);
            case LIKE -> column.like(String.valueOf(values.get(0)));
            case BETWEEN -> column.between(values.get(0)).and(values.get(1));
            case DATE_RANGE -> column.ge(values.get(0)).and(column.le(values.get(1)));
        };
    }

    private void validateArity(FilterSpec filter, FilterOperator operator, List<Object> values) {
        if (operator.isVariableLength()) {
            if (values.isEmpty()) {
                throw new ReportExceptions.InvalidFilter(
                        "Filter '" + filter.field() + "' with operator " + operator.code() + " requires at least one value");
            }
            return;
        }
        if (values.size() != operator.expectedArgs()) {
            throw new ReportExceptions.InvalidFilter(
                    "Filter '" + filter.field() + "' with operator " + operator.code()
                            + " requires exactly " + operator.expectedArgs() + " value(s)");
        }
        for (Object value : values) {
            if (value == null) {
                throw new ReportExceptions.InvalidFilter(
                        "Filter '" + filter.field() + "' does not accept null values");
            }
        }
    }

    // ------------------------------------------------------------------
    // HAVING (optional post-aggregation threshold)
    // ------------------------------------------------------------------

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Condition buildHavingClause(ReportDefinition definition, FieldCatalog catalog) {
        HavingSpec having = definition.having();
        if (having == null) {
            return null;
        }
        MeasureField field = catalog.measure(having.field())
                .orElseThrow(() -> new ReportExceptions.UnknownField(definition.dataSource(), having.field()));
        if (!field.allows(having.aggregation())) {
            throw new ReportExceptions.DisallowedAggregation(having.field(), having.aggregation().code());
        }
        AggregateFunction aggregate = aggregate(having.aggregation(), column(field.column(), field.type()));
        Object threshold = having.threshold();
        return switch (having.operator()) {
            case EQ -> aggregate.eq(threshold);
            case NEQ -> aggregate.ne(threshold);
            case GT -> aggregate.gt(threshold);
            case GTE -> aggregate.ge(threshold);
            case LT -> aggregate.lt(threshold);
            case LTE -> aggregate.le(threshold);
            default -> throw new ReportExceptions.InvalidFilter(
                    "HAVING supports single-value comparison operators only, got " + having.operator().code());
        };
    }

    // ------------------------------------------------------------------
    // Sort (validated against selected dimensions / time bucket / measure aliases)
    // ------------------------------------------------------------------

    private List<SortField<?>> buildSort(ReportDefinition definition,
                                         FieldCatalog catalog,
                                         Map<String, Field<?>> selectableByColumn) {
        List<SortField<?>> orderBy = new ArrayList<>();
        for (SortSpec sort : definition.sorts()) {
            Field<?> selectable = selectableByColumn.get(sort.field());
            if (selectable == null) {
                // Not a selected output column: only a whitelisted dimension may still be
                // referenced; anything else is rejected.
                DimensionField dim = catalog.dimension(sort.field())
                        .orElseThrow(() -> new ReportExceptions.UnknownField(definition.dataSource(), sort.field()));
                if (!dim.sortable()) {
                    throw new ReportExceptions.InvalidField(
                            "Field '" + sort.field() + "' is not sortable for data source '" + definition.dataSource() + "'");
                }
                selectable = column(dim.column(), dim.type());
            }
            orderBy.add(switch (sort.direction()) {
                case ASC -> selectable.asc();
                case DESC -> selectable.desc();
            });
        }
        return orderBy;
    }

    // ------------------------------------------------------------------
    // Pagination + caps
    // ------------------------------------------------------------------

    private PaginationSpec resolvePagination(ReportDefinition definition) {
        PaginationSpec pagination = definition.pagination();
        if (pagination == null) {
            return new PaginationSpec(0, properties.defaultPageSize());
        }
        if (pagination.size() > properties.maxPageSize()) {
            throw new ReportExceptions.PageSizeExceeded(
                    "Requested page size " + pagination.size() + " exceeds maximum " + properties.maxPageSize());
        }
        long projected = (long) pagination.offset() + pagination.size();
        if (projected > properties.maxRows()) {
            throw new ReportExceptions.PageSizeExceeded(
                    "Requested window (offset + size = " + projected + ") exceeds the row cap of " + properties.maxRows());
        }
        return pagination;
    }

    private static <T> Field<T> column(String column, Class<T> type) {
        return DSL.field(DSL.name(column), type);
    }
}
