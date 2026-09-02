package com.none.erp.auth.presentation.rest;

import com.none.erp.auth.application.dto.AuthTokenResponse;
import com.none.erp.auth.application.service.AuthenticationApplicationService;
import com.none.erp.auth.application.dto.TwoFactorDto.AdminSetTwoFactorRequest;
import com.none.erp.auth.application.dto.TwoFactorDto.DisableTwoFactorRequest;
import com.none.erp.auth.application.dto.TwoFactorDto.EnableTwoFactorRequest;
import com.none.erp.auth.application.dto.TwoFactorDto.TwoFactorStatusResponse;
import com.none.erp.auth.application.dto.TwoFactorDto.VerifyTwoFactorRequest;
import com.none.erp.auth.application.service.TwoFactorService;
import com.none.erp.shared.infrastructure.util.NetworkUtils;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/v1/auth/2fa")
@Tag(name = "Two-Factor Authentication", description = "Two-factor challenge and enrollment")
public class TwoFactorAuthController {

    private final AuthenticationApplicationService authService;
    private final TwoFactorService twoFactorService;
    private final NetworkUtils networkUtils;

    public TwoFactorAuthController(AuthenticationApplicationService authService,
                                   TwoFactorService twoFactorService,
                                   NetworkUtils networkUtils) {
        this.authService = authService;
        this.twoFactorService = twoFactorService;
        this.networkUtils = networkUtils;
    }

    @PostMapping("/verify")
    public ResponseEntity<AuthTokenResponse> verifyTwoFactor(@Valid @RequestBody VerifyTwoFactorRequest request,
                                                             HttpServletRequest servletRequest) {
        String deviceInfo = servletRequest.getHeader("User-Agent");
        String clientIp = networkUtils.extractClientIp(servletRequest);
        AuthTokenResponse response = authService.verifyTwoFactor(
                request.challengeRef(), request.code(), deviceInfo, clientIp);
        return ResponseEntity.ok(response);
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/enable")
    public ResponseEntity<TwoFactorStatusResponse> enableTwoFactor(@Valid @RequestBody EnableTwoFactorRequest request) {
        return ResponseEntity.ok(twoFactorService.enableForCurrentUser(request.channel()));
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/disable")
    public ResponseEntity<TwoFactorStatusResponse> disableTwoFactor(@Valid @RequestBody DisableTwoFactorRequest request) {
        return ResponseEntity.ok(twoFactorService.disableForCurrentUser(request.password()));
    }

    @PreAuthorize("hasAuthority('auth:2fa-admin')")
    @PostMapping("/admin/{userId}")
    public ResponseEntity<TwoFactorStatusResponse> adminSetTwoFactor(@PathVariable Long userId,
                                                                    @Valid @RequestBody AdminSetTwoFactorRequest request) {
        return ResponseEntity.ok(twoFactorService.adminSetTwoFactor(userId, request.enabled()));
    }
}
