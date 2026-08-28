package com.none.erp.report.api.controller;

import com.none.erp.report.api.request.ReportRequests.CreateDefinitionRequest;
import com.none.erp.report.api.request.ReportRequests.DefinitionRequest;
import com.none.erp.report.api.request.ReportRequests.RunSavedRequest;
import com.none.erp.report.api.request.ReportRequests.UpdateDefinitionRequest;
import com.none.erp.report.api.response.ReportResponses.DataSourceResponse;
import com.none.erp.report.api.response.ReportResponses.DefinitionPageResponse;
import com.none.erp.report.api.response.ReportResponses.DefinitionResponse;
import com.none.erp.report.api.response.ReportResponses.ReportResultResponse;
import com.none.erp.report.domain.ReportDefinition;
import com.none.erp.report.domain.ReportFormat;
import com.none.erp.report.domain.ReportVisibility;
import com.none.erp.report.service.ReportDataSourceCatalogService;
import com.none.erp.report.service.ReportDefinitionService;
import com.none.erp.report.service.ReportExecutionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST surface of the customizable report engine. Path {@code /api/v1/reports}
 * is dedicated to the engine and does not collide with the legacy reporting
 * dashboard endpoints (a different module). All reads require {@code reports:read};
 * definition mutations require the {@code reports:manage} authority (seeded in
 * V522) so authoring is separated from reading. Every read is org-scoped through
 * {@code CurrentUserContext} inside the services, and all request bodies are
 * Jakarta-validated records.
 */
@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final ReportDataSourceCatalogService catalogService;
    private final ReportDefinitionService definitionService;
    private final ReportExecutionService executionService;

    public ReportController(ReportDataSourceCatalogService catalogService,
                            ReportDefinitionService definitionService,
                            ReportExecutionService executionService) {
        this.catalogService = catalogService;
        this.definitionService = definitionService;
        this.executionService = executionService;
    }

    // ------------------------------------------------------------------
    // (a) Data-source / field-catalog discovery
    // ------------------------------------------------------------------

    @GetMapping("/data-sources")
    @PreAuthorize("hasAuthority('reports:read')")
    public List<DataSourceResponse> listDataSources() {
        return catalogService.listDataSources();
    }

    @GetMapping("/data-sources/{logicalName}")
    @PreAuthorize("hasAuthority('reports:read')")
    public DataSourceResponse getDataSource(@PathVariable String logicalName) {
        return catalogService.getDataSource(logicalName);
    }

    // ------------------------------------------------------------------
    // (b) CRUD saved definitions
    // ------------------------------------------------------------------

    @PostMapping("/definitions")
    @PreAuthorize("hasAuthority('reports:manage')")
    public ResponseEntity<DefinitionResponse> create(@Valid @RequestBody CreateDefinitionRequest request) {
        var saved = definitionService.create(
                request.name(),
                request.definition().toDomain(),
                visibility(request.visibility()),
                request.scheduleCron());
        return ResponseEntity.status(HttpStatus.CREATED).body(DefinitionResponse.from(saved));
    }

    @PutMapping("/definitions/{id}")
    @PreAuthorize("hasAuthority('reports:manage')")
    public DefinitionResponse update(@PathVariable Long id,
                                     @Valid @RequestBody UpdateDefinitionRequest request) {
        var saved = definitionService.update(
                id,
                request.name(),
                request.definition().toDomain(),
                visibility(request.visibility()),
                request.scheduleCron(),
                request.version());
        return DefinitionResponse.from(saved);
    }

    @GetMapping("/definitions")
    @PreAuthorize("hasAuthority('reports:read')")
    public DefinitionPageResponse list(@RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        List<DefinitionResponse> content = definitionService.list(page, size).stream()
                .map(DefinitionResponse::from)
                .toList();
        return new DefinitionPageResponse(content, page, size, definitionService.count());
    }

    @GetMapping("/definitions/{id}")
    @PreAuthorize("hasAuthority('reports:read')")
    public DefinitionResponse get(@PathVariable Long id) {
        return DefinitionResponse.from(definitionService.get(id));
    }

    @DeleteMapping("/definitions/{id}")
    @PreAuthorize("hasAuthority('reports:manage')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        definitionService.delete(id);
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------
    // (c) Run a saved definition by id (with runtime overrides)
    // ------------------------------------------------------------------

    @PostMapping("/definitions/{id}/run")
    @PreAuthorize("hasAuthority('reports:read')")
    public ReportResultResponse runSaved(@PathVariable Long id,
                                         @Valid @RequestBody(required = false) RunSavedRequest request) {
        var overrides = request == null ? null : request.toDomain();
        return ReportResultResponse.from(executionService.executeSaved(id, overrides));
    }

    // ------------------------------------------------------------------
    // (d) Run an ad-hoc definition
    // ------------------------------------------------------------------

    @PostMapping("/run")
    @PreAuthorize("hasAuthority('reports:read')")
    public ReportResultResponse runAdHoc(@Valid @RequestBody DefinitionRequest request) {
        return ReportResultResponse.from(executionService.execute(request.toDomain()));
    }

    // ------------------------------------------------------------------
    // (e) Export a run (CSV / Excel) with correct content-type + disposition
    // ------------------------------------------------------------------

    @PostMapping("/run/export")
    @PreAuthorize("hasAuthority('reports:read')")
    public ResponseEntity<byte[]> exportAdHoc(@Valid @RequestBody DefinitionRequest request,
                                              @RequestParam(defaultValue = "CSV") String format) {
        ReportFormat reportFormat = ReportFormat.fromCode(format);
        ReportDefinition definition = request.toDomain();
        byte[] body = executionService.exportAdHoc(definition, reportFormat);
        return fileResponse(body, reportFormat, "report");
    }

    @PostMapping("/definitions/{id}/export")
    @PreAuthorize("hasAuthority('reports:read')")
    public ResponseEntity<byte[]> exportSaved(@PathVariable Long id,
                                              @Valid @RequestBody(required = false) RunSavedRequest request,
                                              @RequestParam(defaultValue = "CSV") String format) {
        ReportFormat reportFormat = ReportFormat.fromCode(format);
        var overrides = request == null ? null : request.toDomain();
        byte[] body = executionService.exportSaved(id, overrides, reportFormat);
        return fileResponse(body, reportFormat, "report-" + id);
    }

    private ResponseEntity<byte[]> fileResponse(byte[] body, ReportFormat format, String baseName) {
        String filename = baseName + "." + format.fileExtension();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType(format.contentType()))
                .body(body);
    }

    private ReportVisibility visibility(String code) {
        return code == null || code.isBlank() ? ReportVisibility.PRIVATE : ReportVisibility.fromCode(code);
    }
}
