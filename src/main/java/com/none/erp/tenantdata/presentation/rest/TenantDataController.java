package com.none.erp.tenantdata.presentation.rest;

import com.none.erp.tenantdata.application.service.TenantDataExportService;
import com.none.erp.tenantdata.application.service.TenantErasureService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * Tenant-data utility endpoints. Export requires {@code tenantdata:export} (SUPERADMIN +
 * ORGADMIN); DPDP erasure requires {@code tenantdata:manage} and is additionally enforced
 * as super-admin-only inside the service (403 for anyone else).
 */
@RestController
@RequestMapping("/api/v1/tenant-data")
public class TenantDataController {

    private final TenantDataExportService exportService;
    private final TenantErasureService erasureService;

    public TenantDataController(TenantDataExportService exportService, TenantErasureService erasureService) {
        this.exportService = exportService;
        this.erasureService = erasureService;
    }

    /**
     * Streams the organization's JSON data archive. The response is written directly to the
     * output stream (chunked arrays) rather than buffered in a response DTO.
     */
    @GetMapping("/export")
    @PreAuthorize("hasAuthority('tenantdata:export')")
    public void export(@RequestParam(name = "domains", required = false) String domains,
                       HttpServletResponse response) throws IOException {
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"tenant-export.json\"");
        exportService.export(domains, response.getOutputStream());
    }

    @PostMapping("/erasure-request")
    @PreAuthorize("hasAuthority('tenantdata:manage')")
    public ResponseEntity<TenantErasureService.ErasureReceipt> erasureRequest(
            @RequestBody TenantErasureService.ErasureRequest request) {
        return ResponseEntity.ok(erasureService.erase(request));
    }
}
