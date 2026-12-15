package com.none.erp.report.service;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Registers the report-engine configuration properties. */
@Configuration
@EnableConfigurationProperties(ReportEngineProperties.class)
public class ReportEngineConfig {
}
