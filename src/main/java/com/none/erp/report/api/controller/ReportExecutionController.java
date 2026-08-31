package com.none.erp.report.api.controller;

import com.none.erp.report.api.request.ReportRequests.DefinitionRequest;
import com.none.erp.report.api.request.ReportRequests.RunSavedRequest;
import com.none.erp.report.api.response.ReportResponses.ReportResultResponse;
import com.none.erp.report.domain.ReportDefinition;
import com.none.erp.report.domain.ReportFormat;
import com.none.erp.report.service.ReportExecutionService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Report execution and export (CSV / Excel). Ad-hoc definitions run without
 * being saved; saved definitions run by id with optional runtime overrides.
 * Path {@code /api/v1/reports} is dedicated to the engine and does not collide
 * with the legacy reporting dashboard endpoints (a different module).
 */
@RestController
@RequestMapping("/api/v1/reports")
@Tag(name = "Report Execution", description = "Run and export reports")
public class ReportExecutionController {

    private final ReportExecutionService executionService;

    public ReportExecutionController(ReportExecutionService executionService) {
        this.executionService = executionService;
    }

    @PostMapping("/definitions/{id}/run")
    @PreAuthorize("hasAuthority('reports:read')")
    public ReportResultResponse runSaved(@PathVariable Long id,
                                         @Valid @RequestBody(required = false) RunSavedRequest request) {
        var overrides = request == null ? null : request.toDomain();
        return ReportResultResponse.from(executionService.executeSaved(id, overrides));
    }

    @PostMapping("/run")
    @PreAuthorize("hasAuthority('reports:read')")
    public ReportResultResponse runAdHoc(@Valid @RequestBody DefinitionRequest request) {
        return ReportResultResponse.from(executionService.execute(request.toDomain()));
    }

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
}
