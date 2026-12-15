package com.none.erp.report.service;

import com.none.erp.report.domain.Aggregation;
import com.none.erp.report.domain.FilterOperator;
import com.none.erp.report.domain.ReportDefinition;
import com.none.erp.report.domain.SortDirection;
import com.none.erp.report.domain.TimeBucketGranularity;
import com.none.erp.report.domain.catalog.FieldCatalog;
import com.none.erp.report.domain.exception.ReportExceptions;
import com.none.erp.report.service.provider.PaymentMethodProvider;
import com.none.erp.report.service.provider.SalesByProductProvider;
import com.none.erp.report.service.provider.SalesDailyProvider;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.security.DataScopeEvaluator;
import com.none.erp.shared.infrastructure.constant.SecurityConstants;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.conf.ParamType;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Hard tests for the crown-jewel query builder. Uses a standalone Postgres DSL
 * (no DB connection) so the built query can be rendered to SQL text and asserted
 * exhaustively: whitelist enforcement, mandatory org scope, caps, the full filter
 * operator matrix, aggregation/group-by column set, time buckets, and sort.
 */
class ReportQueryBuilderTest {

    private static final long ORG_ID = 42L;
    private static final long USER_ID = 7L;

    private final DSLContext dsl = DSL.using(SQLDialect.POSTGRES);
    private final DataScopeEvaluator dataScopeEvaluator = new DataScopeEvaluator();
    private final ReportEngineProperties properties = new ReportEngineProperties(100, 1000, 50000);
    private ReportQueryBuilder builder;

    private final FieldCatalog salesDaily = new SalesDailyProvider().catalog();
    private final FieldCatalog salesByProduct = new SalesByProductProvider().catalog();
    private final FieldCatalog paymentBreakdown = new PaymentMethodProvider().catalog();

    @BeforeEach
    void setUp() {
        builder = new ReportQueryBuilder(dsl, dataScopeEvaluator, properties);
        CurrentUserContext.set(USER_ID, ORG_ID);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    private String sql(BuiltReportQuery built) {
        return built.select().getSQL(ParamType.INLINED);
    }

    // ------------------------------------------------------------------
    // Whitelist enforcement -> 400
    // ------------------------------------------------------------------

    @Test
    void unknownDimensionFieldRejected() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM)
                .dimension("password")
                .build();

        assertThatThrownBy(() -> builder.build(definition, salesDaily))
                .isInstanceOf(ReportExceptions.UnknownField.class)
                .isInstanceOf(ReportExceptions.ReportValidationException.class);
    }

    @Test
    void unknownMeasureFieldRejected() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("secret_column", Aggregation.SUM)
                .build();

        assertThatThrownBy(() -> builder.build(definition, salesDaily))
                .isInstanceOf(ReportExceptions.UnknownField.class);
    }

    @Test
    void unknownFilterFieldRejected() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM)
                .filter("1=1; DROP TABLE sales", FilterOperator.EQ, "x")
                .build();

        assertThatThrownBy(() -> builder.build(definition, salesDaily))
                .isInstanceOf(ReportExceptions.UnknownField.class);
    }

    @Test
    void unknownSortFieldRejected() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM)
                .sort("injected_column", SortDirection.ASC)
                .build();

        assertThatThrownBy(() -> builder.build(definition, salesDaily))
                .isInstanceOf(ReportExceptions.UnknownField.class);
    }

    @Test
    void unknownTimeBucketFieldRejected() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM)
                .timeBucket("evil_date", TimeBucketGranularity.MONTH)
                .build();

        assertThatThrownBy(() -> builder.build(definition, salesDaily))
                .isInstanceOf(ReportExceptions.UnknownField.class);
    }

    @Test
    void disallowedAggregationRejected() {
        // sale_count allows only COUNT/SUM; AVG is not allowed.
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("sale_count", Aggregation.AVG)
                .build();

        assertThatThrownBy(() -> builder.build(definition, salesDaily))
                .isInstanceOf(ReportExceptions.DisallowedAggregation.class);
    }

    @Test
    void definitionWithoutMeasuresRejected() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .dimension("store_id")
                .build();

        assertThatThrownBy(() -> builder.build(definition, salesDaily))
                .isInstanceOf(ReportExceptions.InvalidDefinition.class);
    }

    // ------------------------------------------------------------------
    // Mandatory organization scope + no client junk
    // ------------------------------------------------------------------

    @Test
    void organizationScopeAlwaysInjectedForRegularUser() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM)
                .dimension("store_id")
                .build();

        String sql = sql(builder.build(definition, salesDaily)).toLowerCase();

        assertThat(sql).contains("organization_id");
        assertThat(sql).contains("42");
        assertThat(sql).contains("reporting_daily_sales_summary");
        // No client-supplied junk ever reaches SQL.
        assertThat(sql).doesNotContain("password");
        assertThat(sql).doesNotContain("drop table");
    }

    @Test
    void everyProviderQueryContainsOrganizationScope() {
        assertThat(sql(builder.build(ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM).build(), salesDaily)))
                .contains("organization_id");
        assertThat(sql(builder.build(ReportDefinition.builder("sales_by_product")
                .measure("quantity", Aggregation.SUM).build(), salesByProduct)))
                .contains("organization_id");
        assertThat(sql(builder.build(ReportDefinition.builder("payment_method_breakdown")
                .measure("amount", Aggregation.SUM).build(), paymentBreakdown)))
                .contains("organization_id");
    }

    @Test
    void superadminReadsCrossTenantWithoutOrgEquality() {
        CurrentUserContext.set(1L, null, List.of(SecurityConstants.ROLE_SUPER_ADMIN), null);
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM)
                .build();

        String sql = sql(builder.build(definition, salesDaily)).toLowerCase();
        // Superadmin: no organization_id = <value> equality is forced.
        assertThat(sql).doesNotContain("organization_id = 42");
    }

    // ------------------------------------------------------------------
    // Caps
    // ------------------------------------------------------------------

    @Test
    void pageSizeOverMaxRejected() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM)
                .pagination(0, 5000)
                .build();

        assertThatThrownBy(() -> builder.build(definition, salesDaily))
                .isInstanceOf(ReportExceptions.PageSizeExceeded.class);
    }

    @Test
    void offsetWindowOverRowCapRejected() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM)
                .pagination(100, 1000) // offset 100000 + 1000 > 50000
                .build();

        assertThatThrownBy(() -> builder.build(definition, salesDaily))
                .isInstanceOf(ReportExceptions.PageSizeExceeded.class);
    }

    @Test
    void defaultPaginationAppliedWhenAbsent() {
        BuiltReportQuery built = builder.build(ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM).build(), salesDaily);

        assertThat(built.size()).isEqualTo(100);
        assertThat(built.page()).isZero();
        // Postgres renders the row limit as "fetch next N rows only".
        assertThat(sql(built).toLowerCase()).contains("fetch next 100 rows only");
    }

    // ------------------------------------------------------------------
    // Filter operator matrix
    // ------------------------------------------------------------------

    @Test
    void filterOperatorMatrixBuildsCorrectPredicates() {
        assertFilterSql(FilterOperator.EQ, List.of(5L), "store_id", "=");
        assertFilterSql(FilterOperator.NEQ, List.of(5L), "store_id", "<>");
        assertFilterSql(FilterOperator.GT, List.of(5L), "store_id", ">");
        assertFilterSql(FilterOperator.GTE, List.of(5L), "store_id", ">=");
        assertFilterSql(FilterOperator.LT, List.of(5L), "store_id", "<");
        assertFilterSql(FilterOperator.LTE, List.of(5L), "store_id", "<=");
    }

    @Test
    void inOperatorBuildsInList() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM)
                .filter("store_id", FilterOperator.IN, 1L, 2L, 3L)
                .build();
        assertThat(sql(builder.build(definition, salesDaily)).toLowerCase()).contains("in (");
    }

    @Test
    void likeOperatorBuildsLike() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM)
                .filter("currency", FilterOperator.LIKE, "US%")
                .build();
        assertThat(sql(builder.build(definition, salesDaily)).toLowerCase()).contains("like");
    }

    @Test
    void betweenOperatorBuildsBetween() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM)
                .filter("business_date", FilterOperator.BETWEEN,
                        LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))
                .build();
        assertThat(sql(builder.build(definition, salesDaily)).toLowerCase()).contains("between");
    }

    @Test
    void dateRangeOperatorBuildsRangePredicate() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM)
                .filter("business_date", FilterOperator.DATE_RANGE,
                        LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))
                .build();
        String sql = sql(builder.build(definition, salesDaily)).toLowerCase();
        assertThat(sql).contains(">=");
        assertThat(sql).contains("<=");
    }

    @Test
    void filterWithWrongArityRejected() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM)
                .filter("business_date", FilterOperator.BETWEEN, LocalDate.of(2026, 1, 1))
                .build();

        assertThatThrownBy(() -> builder.build(definition, salesDaily))
                .isInstanceOf(ReportExceptions.InvalidFilter.class);
    }

    private void assertFilterSql(FilterOperator operator, List<Object> values, String column, String sqlOp) {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM)
                .filter(new com.none.erp.report.domain.FilterSpec(column, operator, values))
                .build();
        String sql = sql(builder.build(definition, salesDaily)).toLowerCase();
        assertThat(sql).contains(column);
        assertThat(sql).contains(sqlOp);
    }

    // ------------------------------------------------------------------
    // Group-by + aggregation column set
    // ------------------------------------------------------------------

    @Test
    void groupByAndAggregationColumnSet() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .dimension("store_id")
                .dimension("currency")
                .measure("net_amount", Aggregation.SUM)
                .measure("gross_amount", Aggregation.AVG)
                .build();

        BuiltReportQuery built = builder.build(definition, salesDaily);
        assertThat(built.columns()).containsExactly("store_id", "currency", "sum_net_amount", "avg_gross_amount");

        String sql = sql(built).toLowerCase();
        assertThat(sql).contains("group by");
        assertThat(sql).contains("sum(");
        assertThat(sql).contains("avg(");
    }

    @Test
    void countAggregationBuilds() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("sale_count", Aggregation.COUNT)
                .build();
        assertThat(sql(builder.build(definition, salesDaily)).toLowerCase()).contains("count(");
    }

    @Test
    void minMaxAggregationsBuild() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.MIN)
                .measure("gross_amount", Aggregation.MAX)
                .build();
        String sql = sql(builder.build(definition, salesDaily)).toLowerCase();
        assertThat(sql).contains("min(");
        assertThat(sql).contains("max(");
    }

    // ------------------------------------------------------------------
    // Time bucket granularities
    // ------------------------------------------------------------------

    @Test
    void timeBucketBuildsDateTruncPerGranularity() {
        for (TimeBucketGranularity granularity : TimeBucketGranularity.values()) {
            ReportDefinition definition = ReportDefinition.builder("sales_daily")
                    .measure("net_amount", Aggregation.SUM)
                    .timeBucket(granularity)
                    .build();
            BuiltReportQuery built = builder.build(definition, salesDaily);
            String sql = sql(built).toLowerCase();
            assertThat(sql).contains("date_trunc(");
            assertThat(sql).contains(granularity.datePart());
            assertThat(built.columns()).contains("time_bucket");
        }
    }

    // ------------------------------------------------------------------
    // Sort validation
    // ------------------------------------------------------------------

    @Test
    void sortOnMeasureAliasBuildsOrderBy() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .measure("net_amount", Aggregation.SUM)
                .sort("sum_net_amount", SortDirection.DESC)
                .build();
        String sql = sql(builder.build(definition, salesDaily)).toLowerCase();
        assertThat(sql).contains("order by");
        assertThat(sql).contains("desc");
    }

    @Test
    void sortOnDimensionBuildsOrderBy() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .dimension("store_id")
                .measure("net_amount", Aggregation.SUM)
                .sort("store_id", SortDirection.ASC)
                .build();
        assertThat(sql(builder.build(definition, salesDaily)).toLowerCase()).contains("order by");
    }

    // ------------------------------------------------------------------
    // HAVING threshold
    // ------------------------------------------------------------------

    @Test
    void havingThresholdBuildsHavingClause() {
        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .dimension("store_id")
                .measure("net_amount", Aggregation.SUM)
                .having(new com.none.erp.report.domain.HavingSpec(
                        "net_amount", Aggregation.SUM, FilterOperator.GT, new BigDecimal("1000")))
                .build();
        assertThat(sql(builder.build(definition, salesDaily)).toLowerCase()).contains("having");
    }
}
