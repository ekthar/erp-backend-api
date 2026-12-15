package com.none.erp.auth.presentation.rest;

import com.none.erp.auth.application.dto.AuthTokenResponse;
import com.none.erp.auth.application.dto.LoginRequest;
import com.none.erp.auth.application.dto.CurrentUserAuthorizationResponse;
import com.none.erp.auth.application.dto.RefreshRequest;
import com.none.erp.auth.application.service.AuthenticationApplicationService;
import com.none.erp.auth.application.service.CurrentUserPermissionService;
import com.none.erp.shared.infrastructure.util.NetworkUtils;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Login, session, and identity endpoints")
public class AuthController {

    private final AuthenticationApplicationService authService;
    private final CurrentUserPermissionService currentUserPermissionService;
    private final NetworkUtils networkUtils;

    public AuthController(AuthenticationApplicationService authService,
                          CurrentUserPermissionService currentUserPermissionService,
                          NetworkUtils networkUtils) {
        this.authService = authService;
        this.currentUserPermissionService = currentUserPermissionService;
        this.networkUtils = networkUtils;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        String deviceInfo = servletRequest.getHeader("User-Agent");
        String clientIp = networkUtils.extractClientIp(servletRequest);

        // Returns AuthTokenResponse (2FA disabled) or LoginChallengeResponse (2FA enabled).
        Object response = authService.login(request, deviceInfo, clientIp);
        return ResponseEntity
                .status(HttpStatus.OK)
                .body(response);
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthTokenResponse> refresh(@RequestBody RefreshRequest request,
                                                     HttpServletRequest servletRequest) {
        String deviceInfo = servletRequest.getHeader("User-Agent");
        String clientIp = networkUtils.extractClientIp(servletRequest);
        // deviceName is optional and null-safe: clients that omit it keep the previous label.
        String deviceName = request.deviceName() == null || request.deviceName().isBlank()
                ? null
                : request.deviceName();
        return ResponseEntity.ok(authService.refreshAccessToken(request.refreshToken(), deviceInfo, clientIp,
                deviceName));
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

    @PreAuthorize("hasAuthority('auth:me')")
    @GetMapping("/permissions")
    public ResponseEntity<List<String>> getCurrentUserPermissions() {
        return ResponseEntity.ok(currentUserPermissionService.getCurrentUserPermissionKeys());
    }
}
