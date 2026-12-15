package com.none.erp.licensing.presentation.rest;

import com.none.erp.licensing.application.dto.LicenseDto;
import com.none.erp.licensing.application.service.LicenseService;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/licenses")
@Tag(name = "Licenses", description = "Offline software licensing: issue, validate, and current plan")
public class LicenseController {

    private final LicenseService service;

    public LicenseController(LicenseService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('licenses:issue')")
    public ResponseEntity<LicenseDto.LicenseIssuedResponse> issue(
            @Valid @RequestBody LicenseDto.IssueLicenseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.issue(request));
    }

    @PostMapping("/activate")
    @PreAuthorize("hasAuthority('licenses:activate')")
    public ResponseEntity<LicenseDto.LicenseIssuedResponse> activate(
            @Valid @RequestBody LicenseDto.IssueLicenseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.activate(request));
    }

    @PostMapping("/validate")
    @PreAuthorize("hasAuthority('licenses:validate')")
    public LicenseDto.LicenseValidationResponse validate(
            @Valid @RequestBody LicenseDto.ValidateLicenseRequest request) {
        return service.validate(request);
    }

    @GetMapping("/current")
    @PreAuthorize("hasAuthority('licenses:read')")
    public LicenseDto.PlanResponse currentPlan() {
        return service.currentPlan(CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new));
    }
}
