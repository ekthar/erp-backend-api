package com.none.erp.report.service;

import com.none.erp.report.domain.ReportDefinition;
import com.none.erp.report.domain.ReportVisibility;
import com.none.erp.report.domain.SavedReportDefinition;
import com.none.erp.report.domain.exception.ReportExceptions;
import com.none.erp.report.repository.ReportDefinitionRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Application service for authoring saved report definitions (CRUD). Every
 * mutation validates the declarative shape against its provider through the SAME
 * query-builder validation path used at execution time (via
 * {@link ReportExecutionService#plan(ReportDefinition)}), so an invalid definition
 * can never be persisted. Org scoping, optimistic locking and audit columns are
 * enforced by the repository.
 */
@Service
public class ReportDefinitionService {

    private final ReportDefinitionRepository repository;
    private final ReportExecutionService executionService;

    public ReportDefinitionService(ReportDefinitionRepository repository,
                                    ReportExecutionService executionService) {
        this.repository = repository;
        this.executionService = executionService;
    }

    /** Validate and persist a new definition. */
    public SavedReportDefinition create(String name, ReportDefinition definition,
                                        ReportVisibility visibility, String scheduleCron) {
        validate(definition);
        SavedReportDefinition toCreate = new SavedReportDefinition(
                null, null, name, definition.dataSource(), definition,
                visibility == null ? ReportVisibility.PRIVATE : visibility,
                scheduleCron, null, null, null, null, 0L);
        return repository.create(toCreate);
    }

    /** Validate and update an existing definition using optimistic locking. */
    public SavedReportDefinition update(Long id, String name, ReportDefinition definition,
                                        ReportVisibility visibility, String scheduleCron, long expectedVersion) {
        validate(definition);
        SavedReportDefinition toUpdate = new SavedReportDefinition(
                id, null, name, definition.dataSource(), definition,
                visibility == null ? ReportVisibility.PRIVATE : visibility,
                scheduleCron, null, null, null, null, expectedVersion);
        return repository.update(toUpdate, expectedVersion);
    }

    public SavedReportDefinition get(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ReportExceptions.DefinitionNotFound(id));
    }

    public Optional<SavedReportDefinition> find(Long id) {
        return repository.findById(id);
    }

    public List<SavedReportDefinition> list(int page, int size) {
        return repository.findAll(page, size);
    }

    public long count() {
        return repository.count();
    }

    public void delete(Long id) {
        if (!repository.deleteById(id)) {
            throw new ReportExceptions.DefinitionNotFound(id);
        }
    }

    /**
     * Run the definition through the resolve + build validation path without
     * executing it. Any whitelist/structural violation surfaces as a
     * {@link ReportExceptions.ReportValidationException} (400).
     */
    private void validate(ReportDefinition definition) {
        executionService.plan(definition);
    }
}
