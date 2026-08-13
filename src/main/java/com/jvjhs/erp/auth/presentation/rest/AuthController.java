package com.jvjhs.erp.auth.presentation.rest;

import com.jvjhs.erp.auth.application.dto.AuthTokenResponse;
import com.jvjhs.erp.auth.application.dto.LoginRequest;
import com.jvjhs.erp.auth.application.service.AuthenticationApplicationService;
import com.jvjhs.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthenticationApplicationService authService;

    public AuthController(AuthenticationApplicationService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ResponseEntity<AuthTokenResponse> login(@RequestBody LoginRequest request) {
        AuthTokenResponse response = authService.login(request);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> getCurrentUserInfo() {
        return ResponseEntity.ok(Map.of(
                "userId", CurrentUserContext.getCurrentUserId().orElse(null),
                "organizationId", CurrentUserContext.getCurrentOrganizationId().orElse(null)
        ));
    }
}