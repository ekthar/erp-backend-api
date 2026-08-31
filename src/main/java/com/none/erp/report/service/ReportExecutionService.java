package com.none.erp.report.service;

import com.none.erp.report.domain.ReportDefinition;
import com.none.erp.report.domain.ReportFormat;
import com.none.erp.report.domain.ReportResult;
import com.none.erp.report.domain.ReportRow;
import com.none.erp.report.domain.ReportRuntimeOverrides;
import com.none.erp.report.domain.SavedReportDefinition;
import com.none.erp.report.domain.exception.ReportExceptions;
import com.none.erp.report.repository.ReportDefinitionRepository;
import com.none.erp.report.repository.ReportQueryPort;
import com.none.erp.report.service.output.ReportOutputWriterFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Orchestrates report execution: resolve the data source, validate + build the
 * query (whitelist-safe), then run it through the {@link ReportQueryPort}. Kept
 * thin and reusable: ad-hoc, saved and exported executions all funnel through the
 * SAME {@link #execute(ReportDefinition)} path, so validation lives in exactly one
 * place (the query builder) and is never duplicated.
 */
@Service
public class ReportExecutionService {

    private final ReportDataSourceRegistry registry;
    private final ReportQueryBuilder queryBuilder;
    private final ReportQueryPort queryPort;
    private final ReportDefinitionRepository definitionRepository;
    private final ReportOutputWriterFactory writerFactory;

    public ReportExecutionService(ReportDataSourceRegistry registry,
                                  ReportQueryBuilder queryBuilder,
                                  ReportQueryPort queryPort,
                                  ReportDefinitionRepository definitionRepository,
                                  ReportOutputWriterFactory writerFactory) {
        this.registry = registry;
        this.queryBuilder = queryBuilder;
        this.queryPort = queryPort;
        this.definitionRepository = definitionRepository;
        this.writerFactory = writerFactory;
    }

    /**
     * Validate, build and execute an ad-hoc report definition. This is the single
     * execution path all other overloads delegate to.
     *
     * @throws ReportExceptions.ReportValidationException on any whitelist / structural violation
     */
    @Transactional(readOnly = true)
    public ReportResult execute(ReportDefinition definition) {
        ReportDataSourceProvider provider = registry.resolve(definition.dataSource());
        BuiltReportQuery built = queryBuilder.build(definition, provider.catalog());
        List<ReportRow> rows = queryPort.fetch(built.select(), built.columns());
        return new ReportResult(built.columns(), rows, built.page(), built.size());
    }

    /**
     * Load a saved definition by id (org-scoped) and execute it, merging any
     * runtime overrides (extra filters / pagination) onto the saved shape first.
     * Uses the same validation + execution path as {@link #execute(ReportDefinition)}.
     *
     * @throws ReportExceptions.DefinitionNotFound when the id is not visible to the caller
     */
    @Transactional(readOnly = true)
    public ReportResult executeSaved(Long definitionId, ReportRuntimeOverrides overrides) {
        SavedReportDefinition saved = definitionRepository.findById(definitionId)
                .orElseThrow(() -> new ReportExceptions.DefinitionNotFound(definitionId));
        ReportRuntimeOverrides effective = overrides == null ? ReportRuntimeOverrides.none() : overrides;
        ReportDefinition merged = effective.applyTo(saved.definition());
        return execute(merged);
    }

    /**
     * Validate and build a report definition without executing it. Useful for
     * dry-run / explain flows and covered directly by unit tests.
     */
    public BuiltReportQuery plan(ReportDefinition definition) {
        ReportDataSourceProvider provider = registry.resolve(definition.dataSource());
        return queryBuilder.build(definition, provider.catalog());
    }

    /** Execute an ad-hoc definition and render the result in the requested format. */
    @Transactional(readOnly = true)
    public byte[] exportAdHoc(ReportDefinition definition, ReportFormat format) {
        return writerFactory.writerFor(format).write(execute(definition));
    }

    /** Execute a saved definition (with overrides) and render it in the requested format. */
    @Transactional(readOnly = true)
    public byte[] exportSaved(Long definitionId, ReportRuntimeOverrides overrides, ReportFormat format) {
        return writerFactory.writerFor(format).write(executeSaved(definitionId, overrides));
    }
}
