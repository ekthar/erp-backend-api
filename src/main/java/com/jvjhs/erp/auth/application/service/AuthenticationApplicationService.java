package com.jvjhs.erp.auth.application.service;

import com.jvjhs.erp.auth.application.dto.AuthTokenResponse;
import com.jvjhs.erp.auth.application.dto.LoginRequest;
import com.jvjhs.erp.auth.domain.model.User;
import com.jvjhs.erp.auth.domain.repository.UserRepository;
import com.jvjhs.erp.shared.infrastructure.security.JwtTokenService;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;

@Service
public class AuthenticationApplicationService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;

    public AuthenticationApplicationService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
    }

    @Transactional(readOnly = true)
    public AuthTokenResponse login(LoginRequest request) {
        User user = userRepository.findByUsername(request.username())
                .orElseThrow(() -> new BadCredentialsException("Invalid username or password1"));

        if (!user.isActive()) {
            throw new IllegalStateException("User account is disabled");
        }
        // --- TEMPORARY DEBUG LOGS ---
        System.out.println("=== PASSWORD DEBUG ===");
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String rawPassword = "Password@123";
        String encoded = encoder.encode(rawPassword);

        System.out.println("Generated Hash: " + encoded);
        System.out.println("Verification Check: " + encoder.matches(rawPassword, encoded));

        System.out.println("Input Raw Password: [" + request.password() + "]");
        System.out.println("Input Password Length: " + request.password().length());
        System.out.println("Stored Hash from DB: [" + user.getPasswordHash() + "]");
        System.out.println("Stored Hash Length: " + (user.getPasswordHash() != null ? user.getPasswordHash().length() : 0));

        boolean matches = passwordEncoder.matches(request.password(), user.getPasswordHash());
        System.out.println("Password Matches Result: " + matches);
        System.out.println("======================");
        if (!matches){
            throw new BadCredentialsException("Invalid username or password2");
        }

        List<String> roles = userRepository.findRoleCodesByUserId(user.getId());

        String token = jwtTokenService.generateAccessToken(
                user.getId(),
                user.getOrganizationId(),
                user.getUsername(),
                roles
        );

        return new AuthTokenResponse(
                token,
                "Bearer",
                jwtTokenService.getExpirationInSeconds(),
                user.getUsername(),
                user.getId(),
                user.getOrganizationId()
        );
    }
}