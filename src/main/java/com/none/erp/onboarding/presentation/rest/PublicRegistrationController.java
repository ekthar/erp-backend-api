package com.none.erp.onboarding.presentation.rest;

import com.none.erp.onboarding.application.dto.OnboardingDto.RegisterRequest;
import com.none.erp.onboarding.application.dto.OnboardingDto.RegisterResponse;
import com.none.erp.onboarding.application.service.PublicRegistrationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public self-registration. Allowed without authentication by {@code SecurityConfig};
 * everything else about onboarding stays behind the existing super-admin permission.
 */
@RestController
@RequestMapping("/api/v1/onboarding")
@Tag(name = "Onboarding", description = "Public self-registration and first-run provisioning")
public class PublicRegistrationController {

    private final PublicRegistrationService publicRegistrationService;

    public PublicRegistrationController(PublicRegistrationService publicRegistrationService) {
        this.publicRegistrationService = publicRegistrationService;
    }

    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(
            @Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(publicRegistrationService.register(request));
    }
}
