package com.none.erp.report.service;

import com.none.erp.report.domain.exception.ReportExceptions;
import com.none.erp.report.service.provider.InventoryValuationProvider;
import com.none.erp.report.service.provider.PaymentMethodProvider;
import com.none.erp.report.service.provider.SalesByProductProvider;
import com.none.erp.report.service.provider.SalesDailyProvider;
import com.none.erp.report.service.provider.TaxSummaryProvider;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReportDataSourceRegistryTest {

    private final ReportDataSourceRegistry registry = new ReportDataSourceRegistry(List.of(
            new SalesDailyProvider(),
            new SalesByProductProvider(),
            new TaxSummaryProvider(),
            new PaymentMethodProvider(),
            new InventoryValuationProvider()
    ));

    @Test
    void resolvesEachSeededProviderByLogicalName() {
        assertThat(registry.resolve("sales_daily")).isInstanceOf(SalesDailyProvider.class);
        assertThat(registry.resolve("sales_by_product")).isInstanceOf(SalesByProductProvider.class);
        assertThat(registry.resolve("tax_summary")).isInstanceOf(TaxSummaryProvider.class);
        assertThat(registry.resolve("payment_method_breakdown")).isInstanceOf(PaymentMethodProvider.class);
        assertThat(registry.resolve("inventory_valuation")).isInstanceOf(InventoryValuationProvider.class);
    }

    @Test
    void registersAllFiveSources() {
        assertThat(registry.registeredNames()).hasSize(5);
    }

    @Test
    void unknownSourceRejected() {
        assertThatThrownBy(() -> registry.resolve("nonexistent"))
                .isInstanceOf(ReportExceptions.UnknownDataSource.class);
    }

    @Test
    void duplicateLogicalNameRejectedAtConstruction() {
        assertThatThrownBy(() -> new ReportDataSourceRegistry(List.of(
                new SalesDailyProvider(), new SalesDailyProvider())))
                .isInstanceOf(IllegalStateException.class);
    }
}
