package com.none.erp.report.service;

import com.none.erp.report.domain.catalog.FieldCatalog;

/**
 * Service-provider interface for a report data source. Each implementation
 * exposes a single read-model over a whitelisted {@link FieldCatalog}. Providers
 * are the ONLY place in the engine that names concrete read-model tables and
 * columns (as string identifiers); the query builder consumes only what the
 * catalog resolves.
 *
 * <p>New report domains are added purely by registering another provider bean:
 * the engine, query builder and endpoints never change.
 */
public interface ReportDataSourceProvider {

    /**
     * Stable logical name clients use to select this data source (e.g.
     * {@code sales_daily}). Must be unique across providers.
     */
    String logicalName();

    /**
     * The immutable whitelist of table, tenant column, time-bucket field,
     * dimensions and measures this source exposes.
     */
    FieldCatalog catalog();
}
