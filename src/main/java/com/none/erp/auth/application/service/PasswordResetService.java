package com.none.erp.auth.application.service;

import com.none.erp.auth.application.dto.PasswordManagementDto.ForgotPasswordRequest;
import com.none.erp.auth.application.dto.PasswordManagementDto.ResetPasswordRequest;
import com.none.erp.auth.domain.model.PasswordResetToken;
import com.none.erp.auth.domain.model.User;
import com.none.erp.auth.domain.repository.PasswordResetTokenRepository;
import com.none.erp.auth.domain.repository.RefreshTokenRepository;
import com.none.erp.auth.domain.repository.UserRepository;
import com.none.erp.communication.application.service.EmailNotificationService;
import com.none.erp.communication.application.service.SmsNotificationService;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.communication.infrastructure.crypto.TokenHasher;
import com.none.erp.communication.infrastructure.config.SesEmailProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;


@Service
public class PasswordResetService {
    private static final String GENERIC_FORGOT_PASSWORD_MESSAGE =
            "If an account exists for that email address, password reset instructions will be sent.";
    private static final int MAX_RESET_REQUESTS_PER_HOUR = 5;

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailNotificationService emailNotificationService;
    private final SmsNotificationService smsNotificationService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final SesEmailProperties emailProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    public PasswordResetService(UserRepository userRepository,
                                PasswordResetTokenRepository tokenRepository,
                                PasswordEncoder passwordEncoder,
                                EmailNotificationService emailNotificationService,
                                SmsNotificationService smsNotificationService,
                                RefreshTokenRepository refreshTokenRepository,
                                SesEmailProperties emailProperties) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailNotificationService = emailNotificationService;
        this.smsNotificationService = smsNotificationService;
        this.refreshTokenRepository = refreshTokenRepository;
        this.emailProperties = emailProperties;
    }

    @Transactional
    public String requestReset(ForgotPasswordRequest request) {
        userRepository.findByEmail(request.email().trim())
                .filter(User::isActive)
                .ifPresent(user -> {
                    OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
                    // Silent throttle: repeated requests for one account neither
                    // create tokens nor queue mail, and the response is unchanged
                    // so the limit leaks nothing. Unknown emails never reach here,
                    // so this caps all real outbound reset volume.
                    if (tokenRepository.countCreatedSince(user.getId(), now.minusHours(1)) >= MAX_RESET_REQUESTS_PER_HOUR) {
                        return;
                    }
                    String rawToken = generateToken();
                    tokenRepository.invalidateActiveForUser(user.getId(), now);
                    tokenRepository.create(
                            user.getId(),
                            TokenHasher.sha256(rawToken),
                            now.plusMinutes(emailProperties.getResetTokenMinutes()),
                            now);
                    emailNotificationService.enqueuePasswordReset(
                            user.getOrganizationId(), user.getId(), user.getEmail(), user.getUsername(), rawToken);
                    smsNotificationService.enqueueSecurityNotification(
                            user.getOrganizationId(), user.getId(), user.getUsername(), user.getPhoneNumber(),
                            NotificationType.PASSWORD_RESET_REQUESTED,
                            "ERP password reset requested. If this was not you, contact your administrator.");
                });
        return GENERIC_FORGOT_PASSWORD_MESSAGE;
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String tokenHash = TokenHasher.sha256(request.token());
        PasswordResetToken token = tokenRepository.findByTokenHashAndUsedFalse(tokenHash)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired password reset token"));
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (token.getExpiryDate() == null || !token.getExpiryDate().isAfter(now)) {
            throw new IllegalArgumentException("Invalid or expired password reset token");
        }
        if (!tokenRepository.consumeIfValid(token.getId(), now)) {
            throw new IllegalArgumentException("Invalid or expired password reset token");
        }

        User user = userRepository.findById(token.getUserId())
                .filter(User::isActive)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired password reset token"));
        User updated = new User(
                user.getId(), user.getOrganizationId(), user.getUsername(),
                passwordEncoder.encode(request.newPassword()), user.getDisplayName(),
                user.isActive(), user.getCreatedAt(), now, user.getEmail(), user.getPhoneNumber());
        userRepository.save(updated);
        refreshTokenRepository.revokeAllForUser(user.getId());
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
