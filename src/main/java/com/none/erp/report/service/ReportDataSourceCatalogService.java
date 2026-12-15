package com.none.erp.report.service;

import com.none.erp.report.api.response.ReportResponses.DataSourceResponse;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Exposes the registered data sources and their whitelisted field catalogs so a
 * UI can build reports dynamically. This is the discovery surface for the
 * "infinite possibilities" thesis: any valid combination of a provider's
 * whitelisted dimensions/measures/filters/time-bucket is a runnable report.
 */
@Service
public class ReportDataSourceCatalogService {

    private final ReportDataSourceRegistry registry;

    public ReportDataSourceCatalogService(ReportDataSourceRegistry registry) {
        this.registry = registry;
    }

    /** All data sources with their catalogs. */
    public List<DataSourceResponse> listDataSources() {
        return registry.all().stream()
                .map(DataSourceResponse::from)
                .toList();
    }

    /** A single data source's catalog. */
    public DataSourceResponse getDataSource(String logicalName) {
        return DataSourceResponse.from(registry.resolve(logicalName));
    }
}
