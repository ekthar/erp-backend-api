package com.none.erp.report.api.controller;

import com.none.erp.report.api.response.ReportResponses.DataSourceResponse;
import com.none.erp.report.service.ReportDataSourceCatalogService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/reports/data-sources")
@Tag(name = "Report Data Sources", description = "Report data-source and field-catalog discovery")
public class ReportDataSourceController {

    private final ReportDataSourceCatalogService catalogService;

    public ReportDataSourceController(ReportDataSourceCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('reports:read')")
    public List<DataSourceResponse> listDataSources() {
        return catalogService.listDataSources();
    }

    @GetMapping("/{logicalName}")
    @PreAuthorize("hasAuthority('reports:read')")
    public DataSourceResponse getDataSource(@PathVariable String logicalName) {
        return catalogService.getDataSource(logicalName);
    }
}
