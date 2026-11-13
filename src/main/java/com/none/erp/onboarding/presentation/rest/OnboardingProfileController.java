package com.none.erp.onboarding.presentation.rest;

import com.none.erp.onboarding.application.dto.OnboardingDto.CompleteProfileRequest;
import com.none.erp.onboarding.application.dto.OnboardingDto.CompleteProfileResponse;
import com.none.erp.onboarding.application.service.BusinessProfileActivationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated second half of progressive onboarding. The public signup endpoint
 * creates the workspace; this endpoint fills in the business profile immediately
 * afterwards, using the signed-in Organization Admin's permissions.
 */
@RestController
@RequestMapping("/api/v1/onboarding")
@Tag(name = "Onboarding", description = "Progressive onboarding and business-profile activation")
public class OnboardingProfileController {

    private final BusinessProfileActivationService activationService;

    public OnboardingProfileController(BusinessProfileActivationService activationService) {
        this.activationService = activationService;
    }

    @PostMapping("/complete-profile")
    @PreAuthorize("hasAuthority('organizations:update')")
    public ResponseEntity<CompleteProfileResponse> completeProfile(
            @Valid @RequestBody CompleteProfileRequest request) {
        return ResponseEntity.ok(activationService.completeProfile(request));
    }
}
