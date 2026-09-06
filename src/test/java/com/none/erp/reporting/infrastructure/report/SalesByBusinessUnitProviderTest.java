package com.none.erp.reporting.infrastructure.report;

import com.none.erp.report.domain.Aggregation;
import com.none.erp.report.domain.ReportDefinition;
import com.none.erp.report.domain.catalog.FieldCatalog;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for the sales-by-business-unit report source: registration key, catalog
 * surface, and that the canonical definitions resolve entirely against the provider's
 * whitelisted catalog (the same validation the report engine applies at execution time).
 */
class SalesByBusinessUnitProviderTest {

    private final SalesByBusinessUnitProvider provider = new SalesByBusinessUnitProvider();

    @Test
    void registersUnderTheSalesByBusinessUnitLogicalName() {
        assertThat(provider.logicalName()).isEqualTo("sales_by_business_unit");
        assertThat(provider.catalog().table()).isEqualTo("reporting_sales_by_business_unit");
        assertThat(provider.catalog().organizationColumn()).isEqualTo("organization_id");
        assertThat(provider.catalog().hasTimeBucketField()).isTrue();
        assertThat(provider.catalog().timeBucketField()).isEqualTo("business_date");
    }

    @Test
    void catalogExposesTheBusinessUnitDimensionAndSalesMeasures() {
        FieldCatalog catalog = provider.catalog();

        assertThat(catalog.dimension("business_unit_id")).isPresent();
        assertThat(catalog.dimension("business_unit_id").orElseThrow().column()).isEqualTo("business_unit_id");
        assertThat(catalog.dimension("store_id")).isPresent();
        assertThat(catalog.dimension("business_date")).isPresent();
        assertThat(catalog.dimension("currency")).isPresent();

        assertThat(catalog.measure("net_amount")).isPresent();
        assertThat(catalog.measure("net_amount").orElseThrow().allowedAggregations())
                .contains(Aggregation.SUM, Aggregation.AVG, Aggregation.MIN, Aggregation.MAX);
        assertThat(catalog.measure("sale_count").orElseThrow().allowedAggregations())
                .contains(Aggregation.SUM, Aggregation.COUNT);
    }

    @Test
    void canonicalDefinitionsResolveAgainstTheProviderCatalog() {
        for (ReportDefinition definition : BusinessUnitReportDefinitions.all()) {
            assertThat(definition.dataSource()).isEqualTo(provider.logicalName());

            definition.dimensions().forEach(dimension ->
                    assertThat(provider.catalog().dimension(dimension.field()))
                            .as("dimension %s must be whitelisted", dimension.field())
                            .isPresent());

            definition.measures().forEach(measure ->
                    assertThat(provider.catalog().measure(measure.field())
                            .map(m -> m.allowedAggregations().contains(measure.aggregation()))
                            .orElse(false))
                            .as("measure %s must allow %s", measure.field(), measure.aggregation())
                            .isTrue());
        }
    }
}
