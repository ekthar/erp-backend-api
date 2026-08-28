package com.none.erp.report.service;

import com.none.erp.report.domain.exception.ReportExceptions;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Resolves a {@link ReportDataSourceProvider} by its logical name. Spring
 * collects every provider bean into the injected list (the same List-injection
 * pattern the projection dispatcher uses), so adding a provider registers a new
 * report domain with zero engine changes.
 */
@Component
public class ReportDataSourceRegistry {

    private final Map<String, ReportDataSourceProvider> providersByName;

    public ReportDataSourceRegistry(List<ReportDataSourceProvider> providers) {
        Map<String, ReportDataSourceProvider> byName = new LinkedHashMap<>();
        for (ReportDataSourceProvider provider : providers) {
            String name = provider.logicalName();
            if (name == null || name.isBlank()) {
                throw new IllegalStateException(
                        "Report data source provider " + provider.getClass().getName() + " has a blank logical name");
            }
            ReportDataSourceProvider existing = byName.putIfAbsent(name, provider);
            if (existing != null) {
                throw new IllegalStateException("Duplicate report data source logical name: " + name);
            }
        }
        this.providersByName = Map.copyOf(byName);
    }

    /**
     * @throws ReportExceptions.UnknownDataSource when no provider is registered under {@code logicalName}
     */
    public ReportDataSourceProvider resolve(String logicalName) {
        ReportDataSourceProvider provider = providersByName.get(logicalName);
        if (provider == null) {
            throw new ReportExceptions.UnknownDataSource(logicalName);
        }
        return provider;
    }

    public boolean contains(String logicalName) {
        return providersByName.containsKey(logicalName);
    }

    public List<String> registeredNames() {
        return List.copyOf(providersByName.keySet());
    }

    /** All registered providers, in registration order. Used by the discovery endpoint. */
    public List<ReportDataSourceProvider> all() {
        return List.copyOf(providersByName.values());
    }
}
