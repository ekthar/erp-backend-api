package com.none.erp.report.service;

import com.none.erp.report.domain.Aggregation;
import com.none.erp.report.domain.ReportDefinition;
import com.none.erp.report.domain.ReportVisibility;
import com.none.erp.report.domain.SavedReportDefinition;
import com.none.erp.report.domain.exception.ReportExceptions;
import com.none.erp.report.repository.ReportDefinitionRepository;
import com.none.erp.report.repository.ReportQueryPort;
import com.none.erp.report.service.output.CsvReportWriter;
import com.none.erp.report.service.output.ReportOutputWriterFactory;
import com.none.erp.report.service.provider.SalesDailyProvider;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.security.DataScopeEvaluator;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * CRUD behaviour of the definition service with the repository DB boundary
 * mocked: happy-path create, validation-before-persist, optimistic-lock conflict
 * (409) surfaced from the repository, and cross-org isolation (a definition from
 * another org is not visible => 404 on get/delete).
 */
@ExtendWith(MockitoExtension.class)
class ReportDefinitionServiceTest {

    @Mock
    private ReportDefinitionRepository repository;

    private final DSLContext dsl = DSL.using(SQLDialect.POSTGRES);
    private ReportDefinitionService service;

    @BeforeEach
    void setUp() {
        ReportDataSourceRegistry registry = new ReportDataSourceRegistry(List.of(new SalesDailyProvider()));
        ReportQueryBuilder builder = new ReportQueryBuilder(
                dsl, new DataScopeEvaluator(), new ReportEngineProperties(100, 1000, 50000));
        ReportOutputWriterFactory writerFactory = new ReportOutputWriterFactory(List.of(new CsvReportWriter()));
        ReportExecutionService execution = new ReportExecutionService(
                registry, builder, org.mockito.Mockito.mock(ReportQueryPort.class), repository, writerFactory);
        service = new ReportDefinitionService(repository, execution);
        CurrentUserContext.set(7L, 42L);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    private ReportDefinition validDefinition() {
        return ReportDefinition.builder("sales_daily")
                .dimension("store_id")
                .measure("net_amount", Aggregation.SUM)
                .build();
    }

    @Test
    void createValidatesAgainstProviderThenPersists() {
        SavedReportDefinition persisted = new SavedReportDefinition(
                1L, 42L, "Net by store", "sales_daily", validDefinition(),
                ReportVisibility.PRIVATE, null, 7L, 7L, null, null, 0L);
        when(repository.create(org.mockito.ArgumentMatchers.any())).thenReturn(persisted);

        SavedReportDefinition result = service.create("Net by store", validDefinition(),
                ReportVisibility.PRIVATE, null);

        assertThat(result.id()).isEqualTo(1L);
        ArgumentCaptor<SavedReportDefinition> captor = ArgumentCaptor.forClass(SavedReportDefinition.class);
        org.mockito.Mockito.verify(repository).create(captor.capture());
        assertThat(captor.getValue().dataSource()).isEqualTo("sales_daily");
    }

    @Test
    void createRejectsAnInvalidDefinitionBeforeReachingRepository() {
        ReportDefinition invalid = ReportDefinition.builder("sales_daily")
                .measure("not_a_real_measure", Aggregation.SUM)
                .build();

        assertThatThrownBy(() -> service.create("bad", invalid, ReportVisibility.PRIVATE, null))
                .isInstanceOf(ReportExceptions.UnknownField.class);
        org.mockito.Mockito.verifyNoInteractions(repository);
    }

    @Test
    void updatePropagatesVersionConflictAsConflict() {
        when(repository.update(org.mockito.ArgumentMatchers.any(), eq(3L)))
                .thenThrow(new ReportExceptions.VersionConflict("stale"));

        assertThatThrownBy(() -> service.update(1L, "n", validDefinition(),
                ReportVisibility.PRIVATE, null, 3L))
                .isInstanceOf(ReportExceptions.VersionConflict.class);
    }

    @Test
    void getRejectsADefinitionOutsideTheCallersScopeAsNotFound() {
        // Repository applies org scope and returns empty for another tenant's definition.
        when(repository.findById(anyLong())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(500L))
                .isInstanceOf(ReportExceptions.DefinitionNotFound.class);
    }

    @Test
    void deleteRejectsWhenNothingVisibleWasDeleted() {
        when(repository.deleteById(500L)).thenReturn(false);

        assertThatThrownBy(() -> service.delete(500L))
                .isInstanceOf(ReportExceptions.DefinitionNotFound.class);
    }
}
