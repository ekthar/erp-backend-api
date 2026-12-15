package com.none.erp.report.service;

import com.none.erp.report.domain.ReportResult;
import com.none.erp.report.domain.ReportRow;
import com.none.erp.report.repository.ReportDefinitionRepository;
import com.none.erp.report.repository.ReportQueryPort;
import com.none.erp.report.service.output.CsvReportWriter;
import com.none.erp.report.service.output.ReportOutputWriterFactory;
import com.none.erp.report.service.provider.InventoryValuationProvider;
import com.none.erp.report.service.provider.SalesDailyProvider;
import com.none.erp.report.service.provider.TaxSummaryProvider;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.security.DataScopeEvaluator;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.Select;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

/**
 * Proves the "configuration, not code" thesis: the Plan EPIC-15 sales / inventory
 * / financial reports are plain {@link com.none.erp.report.domain.ReportDefinition}
 * configurations that validate and run through the ordinary execution path with
 * the query port mocked, producing the expected deterministic column set.
 */
@ExtendWith(MockitoExtension.class)
class PlanReportCatalogTest {

    @Mock
    private ReportQueryPort queryPort;
    @Mock
    private ReportDefinitionRepository definitionRepository;

    private final DSLContext dsl = DSL.using(SQLDialect.POSTGRES);
    private ReportExecutionService service;

    @BeforeEach
    void setUp() {
        ReportDataSourceRegistry registry = new ReportDataSourceRegistry(List.of(
                new SalesDailyProvider(), new InventoryValuationProvider(), new TaxSummaryProvider(),
                new com.none.erp.report.service.provider.CounterShiftReportProvider()));
        ReportQueryBuilder builder = new ReportQueryBuilder(
                dsl, new DataScopeEvaluator(), new ReportEngineProperties(100, 1000, 50000));
        ReportOutputWriterFactory writerFactory = new ReportOutputWriterFactory(List.of(new CsvReportWriter()));
        service = new ReportExecutionService(registry, builder, queryPort, definitionRepository, writerFactory);
        CurrentUserContext.set(7L, 42L);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void monthlySalesByStoreValidatesAndProducesExpectedColumns() {
        when(queryPort.fetch(any(Select.class), anyList())).thenReturn(List.of(new ReportRow(java.util.Map.of())));

        ReportResult result = service.execute(PlanReportCatalog.monthlySalesByStore());

        assertThat(result.columns()).containsExactly(
                "store_id", "time_bucket", "sum_gross_amount", "sum_discount_amount",
                "sum_tax_amount", "sum_net_amount", "sum_sale_count");
    }

    @Test
    void inventoryValuationByProductValidatesAndProducesExpectedColumns() {
        when(queryPort.fetch(any(Select.class), anyList())).thenReturn(List.of());

        ReportResult result = service.execute(PlanReportCatalog.inventoryValuationByProduct());

        assertThat(result.columns()).containsExactly(
                "store_id", "product_id", "sum_quantity_delta", "sum_valuation_delta");
    }

    @Test
    void monthlyTaxSummaryValidatesAndProducesExpectedColumns() {
        when(queryPort.fetch(any(Select.class), anyList())).thenReturn(List.of());

        ReportResult result = service.execute(PlanReportCatalog.monthlyTaxSummary());

        assertThat(result.columns()).containsExactly(
                "store_id", "time_bucket", "sum_taxable_amount", "sum_tax_amount", "sum_document_count");
    }

    @Test
    void allCanonicalConfigurationsValidate() {
        when(queryPort.fetch(any(Select.class), anyList())).thenReturn(List.of());
        PlanReportCatalog.all().forEach(definition ->
                assertThat(service.execute(definition).columns()).isNotEmpty());
    }
}
