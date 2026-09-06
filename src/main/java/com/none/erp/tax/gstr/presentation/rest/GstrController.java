package com.none.erp.tax.gstr.presentation.rest;

import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import com.none.erp.tax.gstr.application.dto.GstrDto;
import com.none.erp.tax.gstr.application.service.Gstr1Service;
import com.none.erp.tax.gstr.application.service.Gstr2bImportService;
import com.none.erp.tax.gstr.application.service.Gstr2bReconciliationService;
import com.none.erp.tax.gstr.application.service.Gstr3bService;
import com.none.erp.tax.gstr.domain.exception.GstrExceptions;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

/**
 * The GSTR toolkit: computed GSTR-1 / GSTR-3B exports, GSTR-2B import, and reconciliation.
 * All reads and writes are strictly scoped to the authenticated organization.
 */
@RestController
@RequestMapping("/api/v1/tax/gstr")
@Tag(name = "GSTR", description = "GSTR-1 / GSTR-3B exports and GSTR-2B import + reconciliation")
public class GstrController {

    private final Gstr1Service gstr1Service;
    private final Gstr3bService gstr3bService;
    private final Gstr2bImportService gstr2bImportService;
    private final Gstr2bReconciliationService gstr2bReconciliationService;

    public GstrController(Gstr1Service gstr1Service,
                          Gstr3bService gstr3bService,
                          Gstr2bImportService gstr2bImportService,
                          Gstr2bReconciliationService gstr2bReconciliationService) {
        this.gstr1Service = gstr1Service;
        this.gstr3bService = gstr3bService;
        this.gstr2bImportService = gstr2bImportService;
        this.gstr2bReconciliationService = gstr2bReconciliationService;
    }

    @GetMapping("/gstr-1")
    @PreAuthorize("hasAuthority('tax:gstr:read')")
    public GstrDto.Gstr1Response gstr1(@RequestParam int month, @RequestParam int year) {
        return gstr1Service.export(requireOrganizationId(), month, year);
    }

    @GetMapping("/gstr-3b")
    @PreAuthorize("hasAuthority('tax:gstr:read')")
    public GstrDto.Gstr3bResponse gstr3b(@RequestParam int month, @RequestParam int year) {
        return gstr3bService.summary(requireOrganizationId(), month, year);
    }

    @PostMapping(value = "/gstr-2b/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('tax:gstr:manage')")
    public GstrDto.Gstr2bImportResponse importGstr2bFile(@RequestParam("file") MultipartFile file,
                                                         @RequestParam int month,
                                                         @RequestParam int year) {
        if (file == null || file.isEmpty()) {
            throw new GstrExceptions.ValidationFailed("Uploaded GSTR-2B JSON file is empty");
        }
        try {
            String json = new String(file.getBytes(), StandardCharsets.UTF_8);
            return gstr2bImportService.importGstr2b(requireOrganizationId(), currentUser(),
                    month, year, json);
        } catch (GstrExceptions.ValidationFailed | GstrExceptions.ImportParseFailed
                 | GstrExceptions.ImportAlreadyReconciled e) {
            throw e;
        } catch (Exception e) {
            throw new GstrExceptions.ValidationFailed("Could not read the uploaded file: " + e.getMessage());
        }
    }

    @PostMapping(value = "/gstr-2b/import", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('tax:gstr:manage')")
    public GstrDto.Gstr2bImportResponse importGstr2bJson(@RequestBody String body,
                                                         @RequestParam int month,
                                                         @RequestParam int year) {
        return gstr2bImportService.importGstr2b(requireOrganizationId(), currentUser(), month, year, body);
    }

    // Spec-defined as GET; it persists match statuses, so it requires the manage permission.
    @GetMapping("/gstr-2b/{importId}/reconcile")
    @PreAuthorize("hasAuthority('tax:gstr:manage')")
    public GstrDto.Gstr2bReconcileResponse reconcile(@PathVariable Long importId) {
        return gstr2bReconciliationService.reconcile(requireOrganizationId(), importId);
    }

    @GetMapping("/gstr-2b/{importId}/reconciliation")
    @PreAuthorize("hasAuthority('tax:gstr:read')")
    public GstrDto.Gstr2bReconciliationResponse reconciliation(@PathVariable Long importId,
                                                               @RequestParam(defaultValue = "0") int page,
                                                               @RequestParam(defaultValue = "20") int size) {
        PageRequestValidator.validate(page, size);
        return gstr2bReconciliationService.reconciliation(requireOrganizationId(), importId, page, size);
    }

    private Long requireOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(() -> new GstrExceptions.ValidationFailed(
                        "An organization context is required for GSTR operations"));
    }

    private Long currentUser() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }
}
