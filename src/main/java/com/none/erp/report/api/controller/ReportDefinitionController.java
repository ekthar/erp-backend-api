package com.none.erp.report.api.controller;

import com.none.erp.report.api.request.ReportRequests.CreateDefinitionRequest;
import com.none.erp.report.api.request.ReportRequests.UpdateDefinitionRequest;
import com.none.erp.report.api.response.ReportResponses.DefinitionPageResponse;
import com.none.erp.report.api.response.ReportResponses.DefinitionResponse;
import com.none.erp.report.domain.ReportVisibility;
import com.none.erp.report.service.ReportDefinitionService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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
 * Saved report definition authoring. Definition mutations require the
 * {@code reports:manage} authority (seeded in V522) so authoring is separated
 * from reading; every read is org-scoped inside the service.
 */
@RestController
@RequestMapping("/api/v1/reports/definitions")
@Tag(name = "Report Definitions", description = "Saved report definition authoring")
public class ReportDefinitionController {

    private final ReportDefinitionService definitionService;

    public ReportDefinitionController(ReportDefinitionService definitionService) {
        this.definitionService = definitionService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('reports:manage')")
    public ResponseEntity<DefinitionResponse> create(@Valid @RequestBody CreateDefinitionRequest request) {
        var saved = definitionService.create(
                request.name(),
                request.definition().toDomain(),
                visibility(request.visibility()),
                request.scheduleCron());
        return ResponseEntity.status(HttpStatus.CREATED).body(DefinitionResponse.from(saved));
    }

    @PutMapping("/{id}")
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

    @GetMapping
    @PreAuthorize("hasAuthority('reports:read')")
    public DefinitionPageResponse list(@RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        List<DefinitionResponse> content = definitionService.list(page, size).stream()
                .map(DefinitionResponse::from)
                .toList();
        return new DefinitionPageResponse(content, page, size, definitionService.count());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('reports:read')")
    public DefinitionResponse get(@PathVariable Long id) {
        return DefinitionResponse.from(definitionService.get(id));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('reports:manage')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        definitionService.delete(id);
        return ResponseEntity.noContent().build();
    }

    private ReportVisibility visibility(String code) {
        return code == null || code.isBlank() ? ReportVisibility.PRIVATE : ReportVisibility.fromCode(code);
    }
}
