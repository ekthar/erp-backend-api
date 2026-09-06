package com.none.erp.onboarding.presentation.rest;

import com.none.erp.onboarding.application.dto.OnboardingDto.CreateOrganizationRequest;
import com.none.erp.onboarding.application.dto.OnboardingDto.CreateOrganizationResponse;
import com.none.erp.onboarding.application.service.OnboardingOrganizationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Organization creation with first-run provisioning. Same endpoint path and permission
 * as before onboarding existed (organizations:create, a super-admin operation — there is
 * intentionally no public signup); the difference is the created tenant now comes out
 * usable: chart of accounts, system roles, first store, and an admin user.
 */
@RestController
@RequestMapping("/api/v1/organizations")
@Tag(name = "Onboarding", description = "Organization creation with first-run provisioning")
public class OnboardingController {

    private final OnboardingOrganizationService onboardingOrganizationService;

    public OnboardingController(OnboardingOrganizationService onboardingOrganizationService) {
        this.onboardingOrganizationService = onboardingOrganizationService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('organizations:create')")
    public ResponseEntity<CreateOrganizationResponse> create(
            @Valid @RequestBody CreateOrganizationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(onboardingOrganizationService.createWithOnboarding(request));
    }
}
