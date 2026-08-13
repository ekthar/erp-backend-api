package com.jvjhs.erp.auth.presentation.rest;

import com.jvjhs.erp.auth.application.dto.AuthTokenResponse;
import com.jvjhs.erp.auth.application.dto.LoginRequest;
import com.jvjhs.erp.auth.application.service.AuthenticationApplicationService;
import com.jvjhs.erp.common.util.NetworkUtils;
import com.jvjhs.erp.shared.infrastructure.security.CurrentUserContext;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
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
    @PostMapping("/force-logout/{userId}")
    public ResponseEntity<Map<String, String>> forceLogoutUser(@PathVariable Long userId) {
        authService.forceLogoutUser(userId);
        return ResponseEntity.ok(Map.of("message", "User sessions revoked successfully"));
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> getCurrentUserInfo() {
        return ResponseEntity.ok(Map.of(
                "userId", CurrentUserContext.getCurrentUserId().orElse(null),
                "organizationId", CurrentUserContext.getCurrentOrganizationId().orElse(null)
        ));
    }
}