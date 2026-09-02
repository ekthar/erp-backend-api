package com.none.erp.auth.application.service;

import com.none.erp.auth.application.dto.LoginChallengeResponse;
import com.none.erp.auth.application.dto.TwoFactorDto.TwoFactorStatusResponse;
import com.none.erp.auth.domain.model.TwoFactorChallenge;
import com.none.erp.auth.domain.model.TwoFactorSettings;
import com.none.erp.auth.domain.model.TwoFactorSettings.DeliveryChannel;
import com.none.erp.auth.domain.model.User;
import com.none.erp.auth.domain.repository.TwoFactorChallengeRepository;
import com.none.erp.auth.domain.repository.TwoFactorSettingsRepository;
import com.none.erp.auth.domain.repository.UserRepository;
import com.none.erp.communication.application.service.EmailNotificationService;
import com.none.erp.communication.application.service.SmsNotificationService;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import com.none.erp.shared.domain.type.ActionType;

/**
 * Two-factor authentication lifecycle with single-responsibility methods:
 * <ul>
 *   <li>{@link #enableForCurrentUser(DeliveryChannel)} / {@link #disableForCurrentUser()} - self service.</li>
 *   <li>{@link #adminSetTwoFactor(Long, boolean)} - admin force (guarded by {@code auth:2fa-admin}).</li>
 *   <li>{@link #issueChallenge(User)} - generate + hash-store an OTP and enqueue delivery.</li>
 *   <li>{@link #verifyChallenge(String, String)} - validate an OTP and resolve the user.</li>
 * </ul>
 * All state changes are organization-scoped and audited.
 */
@Service
public class TwoFactorService {

    private static final Logger log = LoggerFactory.getLogger(TwoFactorService.class);

    static final String PURPOSE_LOGIN = "LOGIN";
    static final int CHALLENGE_TTL_MINUTES = 5;
    static final int MAX_ATTEMPTS = 5;
    private static final String ENTITY_TYPE = "TWO_FACTOR_SETTINGS";

    private final TwoFactorSettingsRepository settingsRepository;
    private final TwoFactorChallengeRepository challengeRepository;
    private final UserRepository userRepository;
    private final OtpCodeService otpCodeService;
    private final EmailNotificationService emailNotificationService;
    private final SmsNotificationService smsNotificationService;
    private final AuditLogWriter auditLogWriter;
    private final PasswordEncoder passwordEncoder;

    public TwoFactorService(TwoFactorSettingsRepository settingsRepository,
                            TwoFactorChallengeRepository challengeRepository,
                            UserRepository userRepository,
                            OtpCodeService otpCodeService,
                            EmailNotificationService emailNotificationService,
                            SmsNotificationService smsNotificationService,
                            AuditLogWriter auditLogWriter,
                            PasswordEncoder passwordEncoder) {
        this.settingsRepository = settingsRepository;
        this.challengeRepository = challengeRepository;
        this.userRepository = userRepository;
        this.otpCodeService = otpCodeService;
        this.emailNotificationService = emailNotificationService;
        this.smsNotificationService = smsNotificationService;
        this.auditLogWriter = auditLogWriter;
        this.passwordEncoder = passwordEncoder;
    }

    /** True when the user has 2FA enabled within the organization. */
    public boolean isEnabled(Long userId, Long organizationId) {
        return settingsRepository.findByUserIdAndOrganizationId(userId, organizationId)
                .map(TwoFactorSettings::isEnabled)
                .orElse(false);
    }

    // ---- Self service ----------------------------------------------------

    @Transactional
    public TwoFactorStatusResponse enableForCurrentUser(DeliveryChannel channel) {
        Long userId = requireCurrentUserId();
        Long organizationId = requireCurrentOrganizationId();
        DeliveryChannel resolvedChannel = channel == null ? DeliveryChannel.EMAIL : channel;

        TwoFactorSettings settings = loadOrCreate(userId, organizationId);
        boolean previouslyEnabled = settings.isEnabled();
        settings.enable(resolvedChannel);
        TwoFactorSettings saved = settingsRepository.save(settings);

        auditLogWriter.write(organizationId, userId, ENTITY_TYPE, userId, ActionType.TWO_FACTOR_ENABLED.name(),
                "{\"enabled\":" + previouslyEnabled + "}",
                "{\"enabled\":true,\"channel\":\"" + resolvedChannel.name() + "\"}");
        return toStatus(saved);
    }

    /**
     * Disables 2FA for the current user. Because disabling 2FA weakens account security, the
     * caller must re-confirm the account password; a missing or wrong password aborts the change.
     */
    @Transactional
    public TwoFactorStatusResponse disableForCurrentUser(String password) {
        Long userId = requireCurrentUserId();
        Long organizationId = requireCurrentOrganizationId();

        // Re-confirm ownership of the account before weakening its security.
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("No authenticated user in context"));
        if (password == null || password.isBlank()
                || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new IllegalArgumentException("Password confirmation is required to disable two-factor authentication");
        }

        TwoFactorSettings settings = loadOrCreate(userId, organizationId);
        boolean previouslyEnabled = settings.isEnabled();
        settings.disable();
        TwoFactorSettings saved = settingsRepository.save(settings);
        challengeRepository.consumePendingForUser(userId, organizationId, OffsetDateTime.now(ZoneOffset.UTC));

        auditLogWriter.write(organizationId, userId, ENTITY_TYPE, userId, ActionType.TWO_FACTOR_DISABLED.name(),
                "{\"enabled\":" + previouslyEnabled + "}", "{\"enabled\":false}");
        return toStatus(saved);
    }

    // ---- Admin force -----------------------------------------------------

    /**
     * Force-enable or force-disable another user's 2FA within the acting admin's organization.
     * When disabling, any pending challenges are revoked. Org-scoping prevents cross-tenant edits.
     */
    @Transactional
    public TwoFactorStatusResponse adminSetTwoFactor(Long targetUserId, boolean enabled) {
        Long actingUserId = requireCurrentUserId();
        Long organizationId = requireCurrentOrganizationId();

        // Resolve the target user and confirm it belongs to the admin's organization.
        User target = userRepository.findById(targetUserId)
                .filter(u -> organizationId.equals(u.getOrganizationId()))
                .orElseThrow(() -> new IllegalArgumentException("Target user not found in your organization"));

        TwoFactorSettings settings = loadOrCreate(target.getId(), organizationId);
        boolean previouslyEnabled = settings.isEnabled();
        if (enabled) {
            settings.enable(settings.getDeliveryChannel());
        } else {
            settings.disable();
        }
        TwoFactorSettings saved = settingsRepository.save(settings);

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (!enabled) {
            challengeRepository.consumePendingForUser(target.getId(), organizationId, now);
        }

        auditLogWriter.write(organizationId, actingUserId, ENTITY_TYPE, target.getId(),
                enabled ? ActionType.TWO_FACTOR_ADMIN_ENABLED.name() : ActionType.TWO_FACTOR_ADMIN_DISABLED.name(),
                "{\"enabled\":" + previouslyEnabled + "}",
                "{\"enabled\":" + enabled + "}");
        return toStatus(saved);
    }

    // ---- Challenge lifecycle --------------------------------------------

    /**
     * Generates an OTP, persists ONLY its SHA-256 hash with an expiry, and enqueues delivery via
     * the channel configured for the user (email outbox or SMS). Never returns the raw code and
     * never throws when the communication provider is disabled; the challenge is still persisted.
     */
    @Transactional
    public LoginChallengeResponse issueChallenge(User user) {
        DeliveryChannel channel = settingsRepository
                .findByUserIdAndOrganizationId(user.getId(), user.getOrganizationId())
                .map(TwoFactorSettings::getDeliveryChannel)
                .orElse(DeliveryChannel.EMAIL);

        String code = otpCodeService.generateCode();
        String codeHash = otpCodeService.hashCode(code);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        String challengeRef = UUID.randomUUID().toString();

        TwoFactorChallenge challenge = new TwoFactorChallenge(
                null, challengeRef, user.getId(), user.getOrganizationId(), codeHash,
                PURPOSE_LOGIN, now.plusMinutes(CHALLENGE_TTL_MINUTES), null, 0, now);
        challengeRepository.create(challenge);

        String maskedDestination = deliverCode(user, channel, code);

        return LoginChallengeResponse.of(challengeRef, channel.name(), maskedDestination);
    }

    /**
     * Validates a submitted OTP against a challenge. On success marks the challenge consumed and
     * returns the associated user; on failure increments attempts and throws BadCredentials.
     */
    @Transactional
    public User verifyChallenge(String challengeRef, String code) {
        TwoFactorChallenge challenge = challengeRepository
                .findByChallengeRef(challengeRef)
                .orElseThrow(() -> new BadCredentialsException("Invalid or expired verification code"));

        // A challenge minted for any other purpose (e.g. a future step-up flow) must never
        // complete a login, so we reject anything that is not a LOGIN challenge.
        if (!PURPOSE_LOGIN.equals(challenge.getPurpose())) {
            throw new BadCredentialsException("Invalid or expired verification code");
        }
        if (challenge.isConsumed()) {
            throw new BadCredentialsException("Invalid or expired verification code");
        }
        if (challenge.isExpired()) {
            throw new BadCredentialsException("Invalid or expired verification code");
        }
        if (challenge.getAttemptCount() >= MAX_ATTEMPTS) {
            throw new BadCredentialsException("Too many verification attempts");
        }
        // Re-confirm 2FA is still enabled: a challenge issued before a self/admin disable must
        // not be able to mint tokens during its remaining TTL. This closes the window between
        // issuance and verification (and any race with challenge revocation on disable).
        if (!isEnabled(challenge.getUserId(), challenge.getOrganizationId())) {
            throw new BadCredentialsException("Invalid or expired verification code");
        }

        String submittedHash = otpCodeService.hashCode(code == null ? "" : code);
        if (!otpCodeService.hashesMatch(submittedHash, challenge.getCodeHash())) {
            // Guarded atomic increment: refuses an exhausted or consumed challenge, so concurrent
            // wrong submissions can never drive the counter past the maximum.
            int attempts = challengeRepository.incrementAttemptIfOpen(
                    challenge.getId(), challenge.getOrganizationId(), MAX_ATTEMPTS);
            if (attempts == 0) {
                // The challenge is no longer open: exhausted, or consumed concurrently.
                throw new BadCredentialsException("Too many verification attempts");
            }
            throw new BadCredentialsException("Invalid or expired verification code");
        }

        // Conditional consume: two concurrent correct submissions race on this single UPDATE and
        // exactly one of them affects a row, so exactly one token mint can ever happen.
        if (challengeRepository.markConsumed(
                challenge.getId(), challenge.getOrganizationId(), OffsetDateTime.now(ZoneOffset.UTC)) != 1) {
            throw new BadCredentialsException("Invalid or expired verification code");
        }
        return userRepository.findById(challenge.getUserId())
                .filter(User::isActive)
                .orElseThrow(() -> new BadCredentialsException("User no longer exists"));
    }

    // ---- Helpers ---------------------------------------------------------

    private String deliverCode(User user, DeliveryChannel channel, String code) {
        if (channel == DeliveryChannel.SMS) {
            smsNotificationService.enqueueSecurityNotification(
                    user.getOrganizationId(), user.getId(), user.getPhoneNumber(),
                    NotificationType.TWO_FACTOR_OTP, Map.of("code", code));
            return maskPhone(user.getPhoneNumber());
        }
        // EMAIL: enqueue to the email outbox, never letting delivery failures break login.
        try {
            emailNotificationService.enqueueTwoFactorOtp(
                    user.getOrganizationId(), user.getId(), user.getEmail(), user.getUsername(), code);
        } catch (RuntimeException exception) {
            log.warn("Could not queue two-factor OTP email for user {}; challenge remains valid",
                    user.getId(), exception);
        }
        return maskEmail(user.getEmail());
    }

    private TwoFactorSettings loadOrCreate(Long userId, Long organizationId) {
        return settingsRepository.findByUserIdAndOrganizationId(userId, organizationId)
                .orElseGet(() -> TwoFactorSettings.createNew(userId, organizationId));
    }

    private TwoFactorStatusResponse toStatus(TwoFactorSettings settings) {
        return new TwoFactorStatusResponse(settings.isEnabled(), settings.getDeliveryChannel().name());
    }

    private Long requireCurrentUserId() {
        return CurrentUserContext.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("No authenticated user in context"));
    }

    private Long requireCurrentOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(() -> new IllegalStateException("No organization in context"));
    }

    private String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        int at = email.indexOf('@');
        if (at <= 1) {
            return "*" + (at >= 0 ? email.substring(at) : "");
        }
        return email.charAt(0) + "***" + email.substring(at);
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String trimmed = phone.trim();
        if (trimmed.length() <= 4) {
            return "****";
        }
        return "****" + trimmed.substring(trimmed.length() - 4);
    }
}
