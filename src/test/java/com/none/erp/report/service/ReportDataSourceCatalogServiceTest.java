package com.none.erp.report.service;

import com.none.erp.report.api.response.ReportResponses.DataSourceResponse;
import com.none.erp.report.service.provider.InventoryValuationProvider;
import com.none.erp.report.service.provider.PaymentMethodProvider;
import com.none.erp.report.service.provider.SalesByProductProvider;
import com.none.erp.report.service.provider.SalesDailyProvider;
import com.none.erp.report.service.provider.TaxSummaryProvider;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the discovery service exposes every registered provider with its full
 * whitelisted field catalog, so a UI can build reports dynamically.
 */
class ReportDataSourceCatalogServiceTest {

    private final ReportDataSourceRegistry registry = new ReportDataSourceRegistry(List.of(
            new SalesDailyProvider(),
            new SalesByProductProvider(),
            new TaxSummaryProvider(),
            new PaymentMethodProvider(),
            new InventoryValuationProvider()));
    private final ReportDataSourceCatalogService service = new ReportDataSourceCatalogService(registry);

    @Test
    void listsAllDataSourcesWithCatalogs() {
        List<DataSourceResponse> sources = service.listDataSources();

        assertThat(sources).extracting(DataSourceResponse::dataSource)
                .containsExactlyInAnyOrder("sales_daily", "sales_by_product",
                        "tax_summary", "payment_method_breakdown", "inventory_valuation");
    }

    @Test
    void exposesDimensionsAndMeasuresWithAllowedAggregations() {
        DataSourceResponse salesDaily = service.getDataSource("sales_daily");

        assertThat(salesDaily.table()).isEqualTo("reporting_daily_sales_summary");
        assertThat(salesDaily.timeBucketField()).isEqualTo("business_date");
        assertThat(salesDaily.dimensions()).extracting("name")
                .contains("store_id", "currency", "business_date");
        assertThat(salesDaily.measures()).extracting("name")
                .contains("net_amount", "gross_amount", "sale_count");
        var netAmount = salesDaily.measures().stream()
                .filter(m -> m.name().equals("net_amount")).findFirst().orElseThrow();
        assertThat(netAmount.allowedAggregations()).contains("SUM", "AVG", "MIN", "MAX");
    }
}
