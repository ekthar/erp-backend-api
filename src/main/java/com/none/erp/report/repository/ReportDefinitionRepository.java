package com.none.erp.report.repository;

import com.none.erp.report.domain.SavedReportDefinition;

import java.util.List;
import java.util.Optional;

/**
 * Persistence boundary for user-authored {@link SavedReportDefinition}s. Writes
 * touch ONLY the engine-owned {@code report_definitions} table; the query
 * execution path (reporting_* read models) is a separate port
 * ({@link ReportQueryPort}). Isolating this behind an interface lets services and
 * unit tests mock the database boundary.
 *
 * <p>All operations are organization-scoped. A {@code null} effective organization
 * (super administrator) reads across tenants; regular users are confined to their
 * own tenant. Visibility governs which same-tenant definitions a caller can see.
 */
public interface ReportDefinitionRepository {

    /** Insert a new definition, returning it with its generated id/audit/version. */
    SavedReportDefinition create(SavedReportDefinition definition);

    /**
     * Update an existing definition using optimistic locking.
     *
     * @param expectedVersion the version the caller believes is current
     * @return the updated definition
     * @throws com.none.erp.report.domain.exception.ReportExceptions.DefinitionNotFound when the id is not visible in the caller's scope
     * @throws com.none.erp.report.domain.exception.ReportExceptions.VersionConflict when {@code expectedVersion} does not match the stored version
     */
    SavedReportDefinition update(SavedReportDefinition definition, long expectedVersion);

    /** Find a single definition visible to the caller (own org + visibility rules). */
    Optional<SavedReportDefinition> findById(Long id);

    /** List definitions visible to the caller, newest first, paginated. */
    List<SavedReportDefinition> findAll(int page, int size);

    /** Count definitions visible to the caller (for pagination metadata). */
    long count();

    /**
     * Delete a definition the caller owns/can manage.
     *
     * @return {@code true} when a row was deleted
     */
    boolean deleteById(Long id);
}
