package com.none.erp.auth.presentation.rest;

import com.none.erp.auth.application.dto.AuthTokenResponse;
import com.none.erp.auth.application.dto.LoginRequest;
import com.none.erp.auth.application.dto.CurrentUserAuthorizationResponse;
import com.none.erp.auth.application.service.AuthenticationApplicationService;
import com.none.erp.auth.application.service.CurrentUserPermissionService;
import com.none.erp.auth.application.service.PasswordResetService;
import com.none.erp.auth.application.service.TwoFactorService;
import com.none.erp.auth.application.dto.PasswordManagementDto.ForgotPasswordRequest;
import com.none.erp.auth.application.dto.PasswordManagementDto.ResetPasswordRequest;
import com.none.erp.auth.application.dto.TwoFactorDto.AdminSetTwoFactorRequest;
import com.none.erp.auth.application.dto.TwoFactorDto.EnableTwoFactorRequest;
import com.none.erp.auth.application.dto.TwoFactorDto.TwoFactorStatusResponse;
import com.none.erp.auth.application.dto.TwoFactorDto.VerifyTwoFactorRequest;
import com.none.erp.shared.infrastructure.util.NetworkUtils;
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
    private final CurrentUserPermissionService currentUserPermissionService;
    private final TwoFactorService twoFactorService;

    public AuthController(AuthenticationApplicationService authService,
                          PasswordResetService passwordResetService,
                          CurrentUserPermissionService currentUserPermissionService,
                          TwoFactorService twoFactorService) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
        this.currentUserPermissionService = currentUserPermissionService;
        this.twoFactorService = twoFactorService;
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
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        String deviceInfo = servletRequest.getHeader("User-Agent");
        String clientIp = NetworkUtils.extractClientIp(servletRequest);

        // Returns AuthTokenResponse (2FA disabled) or LoginChallengeResponse (2FA enabled).
        Object response = authService.login(request, deviceInfo, clientIp);
        return ResponseEntity
                .status(HttpStatus.OK)
                .body(response);
    }

    @PostMapping("/2fa/verify")
    public ResponseEntity<AuthTokenResponse> verifyTwoFactor(@Valid @RequestBody VerifyTwoFactorRequest request,
                                                             HttpServletRequest servletRequest) {
        String deviceInfo = servletRequest.getHeader("User-Agent");
        String clientIp = NetworkUtils.extractClientIp(servletRequest);
        AuthTokenResponse response = authService.verifyTwoFactor(
                request.challengeRef(), request.code(), deviceInfo, clientIp);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/2fa/enable")
    public ResponseEntity<TwoFactorStatusResponse> enableTwoFactor(@Valid @RequestBody EnableTwoFactorRequest request) {
        return ResponseEntity.ok(twoFactorService.enableForCurrentUser(request.channel()));
    }

    @PostMapping("/2fa/disable")
    public ResponseEntity<TwoFactorStatusResponse> disableTwoFactor() {
        return ResponseEntity.ok(twoFactorService.disableForCurrentUser());
    }

    @PreAuthorize("hasAuthority('auth:2fa-admin')")
    @PostMapping("/2fa/admin/{userId}")
    public ResponseEntity<TwoFactorStatusResponse> adminSetTwoFactor(@PathVariable Long userId,
                                                                    @Valid @RequestBody AdminSetTwoFactorRequest request) {
        return ResponseEntity.ok(twoFactorService.adminSetTwoFactor(userId, request.enabled()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthTokenResponse> refresh(@RequestBody Map<String, String> request,
                                                     HttpServletRequest servletRequest) {
        String refreshToken = request.get("refreshToken");
        String deviceInfo = servletRequest.getHeader("User-Agent");
        String clientIp = NetworkUtils.extractClientIp(servletRequest);
        return ResponseEntity.ok(authService.refreshAccessToken(refreshToken, deviceInfo, clientIp));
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
        CurrentUserAuthorizationResponse authorization =
                currentUserPermissionService.getCurrentUserAuthorization();

        Map<String, Object> response = new HashMap<>();
        // Preserve legacy keys so existing clients continue to work.
        response.put("userId", authorization.userId());
        response.put("organizationId", authorization.organizationId());
        // UI authorization payload: page-restriction + HTTP-restriction data.
        response.put("activeStoreId", authorization.activeStoreId());
        response.put("roles", authorization.roles());
        response.put("permissions", authorization.permissions());
        return ResponseEntity.ok(response);
    }
}