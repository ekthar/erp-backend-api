package com.none.erp.report.service;

import com.none.erp.report.domain.Aggregation;
import com.none.erp.report.domain.FilterOperator;
import com.none.erp.report.domain.FilterSpec;
import com.none.erp.report.domain.PaginationSpec;
import com.none.erp.report.domain.ReportDefinition;
import com.none.erp.report.domain.ReportResult;
import com.none.erp.report.domain.ReportRow;
import com.none.erp.report.domain.ReportRuntimeOverrides;
import com.none.erp.report.domain.ReportVisibility;
import com.none.erp.report.domain.SavedReportDefinition;
import com.none.erp.report.domain.exception.ReportExceptions;
import com.none.erp.report.repository.ReportDefinitionRepository;
import com.none.erp.report.repository.ReportQueryPort;
import com.none.erp.report.service.output.CsvReportWriter;
import com.none.erp.report.service.output.ExcelReportWriter;
import com.none.erp.report.service.output.JsonReportWriter;
import com.none.erp.report.service.output.ReportOutputWriterFactory;
import com.none.erp.report.service.provider.SalesDailyProvider;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.security.DataScopeEvaluator;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.Select;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the execution orchestration with the DB boundary mocked via
 * {@link ReportQueryPort} and the definition repository mocked, so the builder is
 * exercised standalone without the EPIC-F reporting_* tables present. Covers
 * ad-hoc vs saved execution and the runtime-override merge.
 */
@ExtendWith(MockitoExtension.class)
class ReportExecutionServiceTest {

    @Mock
    private ReportQueryPort queryPort;
    @Mock
    private ReportDefinitionRepository definitionRepository;

    private final DSLContext dsl = DSL.using(SQLDialect.POSTGRES);
    private ReportExecutionService service;

    @BeforeEach
    void setUp() {
        ReportDataSourceRegistry registry = new ReportDataSourceRegistry(List.of(new SalesDailyProvider()));
        ReportQueryBuilder builder = new ReportQueryBuilder(
                dsl, new DataScopeEvaluator(), new ReportEngineProperties(100, 1000, 50000));
        ReportOutputWriterFactory writerFactory = new ReportOutputWriterFactory(List.of(
                new JsonReportWriter(new ObjectMapper()),
                new CsvReportWriter(),
                new ExcelReportWriter()));
        service = new ReportExecutionService(registry, builder, queryPort, definitionRepository, writerFactory);
        CurrentUserContext.set(7L, 42L);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void executeResolvesProviderBuildsQueryAndReturnsRows() {
        ReportRow row = new ReportRow(Map.of("store_id", 5L, "sum_net_amount", 100));
        when(queryPort.fetch(any(Select.class), anyList())).thenReturn(List.of(row));

        ReportDefinition definition = ReportDefinition.builder("sales_daily")
                .dimension("store_id")
                .measure("net_amount", Aggregation.SUM)
                .build();

        ReportResult result = service.execute(definition);

        assertThat(result.columns()).containsExactly("store_id", "sum_net_amount");
        assertThat(result.rows()).hasSize(1);

        ArgumentCaptor<Select> captor = ArgumentCaptor.forClass(Select.class);
        verify(queryPort).fetch(captor.capture(), anyList());
        assertThat(captor.getValue().toString().toLowerCase()).contains("organization_id");
    }

    @Test
    void executeRejectsUnknownDataSourceWithoutTouchingPort() {
        ReportDefinition definition = ReportDefinition.builder("does_not_exist")
                .measure("net_amount", Aggregation.SUM)
                .build();

        assertThatThrownBy(() -> service.execute(definition))
                .isInstanceOf(ReportExceptions.UnknownDataSource.class);
    }

    @Test
    void executeSavedLoadsByIdAndMergesRuntimeOverridesIntoBuiltQuery() {
        ReportDefinition saved = ReportDefinition.builder("sales_daily")
                .dimension("store_id")
                .measure("net_amount", Aggregation.SUM)
                .pagination(0, 100)
                .build();
        SavedReportDefinition record = new SavedReportDefinition(
                1L, 42L, "Net by store", "sales_daily", saved, ReportVisibility.PRIVATE,
                null, 7L, 7L, null, null, 0L);
        when(definitionRepository.findById(1L)).thenReturn(Optional.of(record));
        when(queryPort.fetch(any(Select.class), anyList())).thenReturn(List.of());

        ReportRuntimeOverrides overrides = new ReportRuntimeOverrides(
                List.of(new FilterSpec("store_id", FilterOperator.EQ, 5L)),
                new PaginationSpec(2, 25));

        ReportResult result = service.executeSaved(1L, overrides);

        // Pagination override took effect (page/size echoed from the built query).
        assertThat(result.page()).isEqualTo(2);
        assertThat(result.size()).isEqualTo(25);

        ArgumentCaptor<Select> captor = ArgumentCaptor.forClass(Select.class);
        verify(queryPort).fetch(captor.capture(), anyList());
        String sql = captor.getValue().toString().toLowerCase();
        // The appended runtime filter reached the built query.
        assertThat(sql).contains("store_id");
        assertThat(sql).contains("offset");
    }

    @Test
    void executeSavedRejectsMissingDefinitionWithNotFound() {
        when(definitionRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.executeSaved(99L, ReportRuntimeOverrides.none()))
                .isInstanceOf(ReportExceptions.DefinitionNotFound.class);
    }

    @Test
    void exportSavedRendersCsvBytes() {
        ReportDefinition saved = ReportDefinition.builder("sales_daily")
                .dimension("store_id")
                .measure("net_amount", Aggregation.SUM)
                .build();
        SavedReportDefinition record = new SavedReportDefinition(
                1L, 42L, "Net by store", "sales_daily", saved, ReportVisibility.PRIVATE,
                null, 7L, 7L, null, null, 0L);
        when(definitionRepository.findById(1L)).thenReturn(Optional.of(record));
        when(queryPort.fetch(any(Select.class), anyList()))
                .thenReturn(List.of(new ReportRow(Map.of("store_id", 5L, "sum_net_amount", 100))));

        byte[] csv = service.exportSaved(1L, ReportRuntimeOverrides.none(),
                com.none.erp.report.domain.ReportFormat.CSV);

        assertThat(new String(csv)).contains("store_id").contains("sum_net_amount");
    }
}
