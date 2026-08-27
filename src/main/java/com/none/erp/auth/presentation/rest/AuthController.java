package com.none.erp.auth.presentation.rest;

import com.none.erp.auth.application.dto.AuthTokenResponse;
import com.none.erp.auth.application.dto.LoginRequest;
import com.none.erp.auth.application.service.AuthenticationApplicationService;
import com.none.erp.auth.application.service.PasswordResetService;
import com.none.erp.auth.application.dto.PasswordManagementDto.ForgotPasswordRequest;
import com.none.erp.auth.application.dto.PasswordManagementDto.ResetPasswordRequest;
import com.none.erp.shared.infrastructure.util.NetworkUtils;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Endpoints for managing authentication")
public class AuthController {

    private final AuthenticationApplicationService authService;
    private final PasswordResetService passwordResetService;

    public AuthController(AuthenticationApplicationService authService,
                          PasswordResetService passwordResetService) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request) {
        return ResponseEntity.ok(Map.of("message", passwordResetService.requestReset(request)));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Void> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request) {
        passwordResetService.resetPassword(request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/login")
    public ResponseEntity<AuthTokenResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        String deviceInfo = servletRequest.getHeader("User-Agent");
        String clientIp = NetworkUtils.extractClientIp(servletRequest);

        AuthTokenResponse response = authService.login(request, deviceInfo, clientIp);
        return ResponseEntity
                .status(HttpStatus.OK)
                .body(response);
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthTokenResponse> refresh(@RequestBody Map<String, String> request) {
        String refreshToken = request.get("refreshToken");
        return ResponseEntity.ok(authService.refreshAccessToken(refreshToken));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(@RequestBody Map<String, String> request) {
        String refreshToken = request.get("refreshToken");
        if (refreshToken != null) {
            authService.logout(refreshToken);
        }
        return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
    }

    @PreAuthorize("hasAuthority('auth:force-logout')")
    @PostMapping("/force-logout/{userId}")
    public ResponseEntity<Map<String, String>> forceLogoutUser(@PathVariable Long userId) {
        authService.forceLogoutUser(userId);
        return ResponseEntity.ok(Map.of("message", "User sessions revoked successfully"));
    }

    @PreAuthorize("hasAuthority('auth:me')")
    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> getCurrentUserInfo() {
        Map<String, Object> response = new HashMap<>();
        response.put("userId", CurrentUserContext.getCurrentUserId().orElse(null));
        response.put("organizationId", CurrentUserContext.getCurrentOrganizationId().orElse(null));
        return ResponseEntity.ok(response);
    }
}