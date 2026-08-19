package com.ruledbooks.erp.auth.presentation.rest;

import com.ruledbooks.erp.auth.application.dto.AuthTokenResponse;
import com.ruledbooks.erp.auth.application.dto.LoginRequest;
import com.ruledbooks.erp.auth.application.service.AuthenticationApplicationService;
import com.ruledbooks.erp.common.util.NetworkUtils;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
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

    public AuthController(AuthenticationApplicationService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ResponseEntity<AuthTokenResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        String deviceInfo = servletRequest.getHeader("User-Agent");
        String clientIp = NetworkUtils.extractClientIp(servletRequest);

//        return ResponseEntity.ok(authService.login(request, deviceInfo, clientIp));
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

    // Admin endpoint to forcefully invalidate all sessions for a specific user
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