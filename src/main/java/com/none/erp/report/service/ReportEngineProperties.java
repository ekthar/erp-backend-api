package com.none.erp.report.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Tunable safety limits for the report engine. Mirrors the outbox-relay
 * properties style: an immutable record bound from {@code erp.report.engine.*}
 * with validated defaults, so caps are configuration-backed rather than hard
 * literals scattered through the query builder.
 *
 * @param defaultPageSize page size applied when a definition omits pagination
 * @param maxPageSize     hard upper bound on a single page (over-cap is rejected)
 * @param maxRows         absolute cap on rows a single report execution may return
 */
@ConfigurationProperties(prefix = "erp.report.engine")
public record ReportEngineProperties(
        @DefaultValue("100") int defaultPageSize,
        @DefaultValue("1000") int maxPageSize,
        @DefaultValue("50000") int maxRows
) {
    public ReportEngineProperties {
        if (defaultPageSize <= 0) {
            throw new IllegalArgumentException("erp.report.engine.default-page-size must be positive");
        }
        if (maxPageSize <= 0) {
            throw new IllegalArgumentException("erp.report.engine.max-page-size must be positive");
        }
        if (maxRows <= 0) {
            throw new IllegalArgumentException("erp.report.engine.max-rows must be positive");
        }
        if (defaultPageSize > maxPageSize) {
            throw new IllegalArgumentException(
                    "erp.report.engine.default-page-size must not exceed max-page-size");
        }
        if (maxPageSize > maxRows) {
            throw new IllegalArgumentException(
                    "erp.report.engine.max-page-size must not exceed max-rows");
        }
    }
}
