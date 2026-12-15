package com.none.erp.tax.presentation.rest;

import com.none.erp.tax.application.dto.TaxDto;
import com.none.erp.tax.application.service.TaxConfigurationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tax/registrations")
@Tag(name = "GST Registrations", description = "GST registration masters")
public class TaxRegistrationController {

    private final TaxConfigurationService taxConfigurationService;

    public TaxRegistrationController(TaxConfigurationService taxConfigurationService) {
        this.taxConfigurationService = taxConfigurationService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('tax-config:write')")
    public ResponseEntity<TaxDto.RegistrationResponse> createRegistration(
            @Valid @RequestBody TaxDto.RegistrationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taxConfigurationService.createRegistration(request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('tax-config:read')")
    public ResponseEntity<List<TaxDto.RegistrationResponse>> registrations() {
        return ResponseEntity.ok(taxConfigurationService.registrations());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('tax-config:write')")
    public ResponseEntity<Void> deactivateRegistration(
            @PathVariable Long id,
            @RequestParam Long expectedVersion) {
        taxConfigurationService.deactivateRegistration(id, expectedVersion);
        return ResponseEntity.noContent().build();
    }
}
