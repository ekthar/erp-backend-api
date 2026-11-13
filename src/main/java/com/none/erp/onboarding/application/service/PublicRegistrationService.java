package com.none.erp.onboarding.application.service;

import com.none.erp.onboarding.application.dto.OnboardingDto;
import com.none.erp.organization.contract.OrganizationContract;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.user.contract.UserProvisioningContract;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Locale;

/**
 * Public self-registration: creates a real, immediately usable tenant from just a
 * company name, an administrator name, and an email/password. The full business
 * profile (legal name, phone, address, GST) is collected later through the
 * authenticated activation flow, so progressive onboarding never blocks the first
 * sign-in.
 *
 * <p>There is no authenticated user on this path, but several audit columns are
 * {@code NOT NULL}. The service temporarily acts as the seeded platform super-admin
 * for the tenant-root insert, then switches to the newly created Organization Admin
 * for remaining tenant-scoped writes. The caller's context is always restored, even
 * when provisioning fails.
 */
@Service
public class PublicRegistrationService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_SUFFIX_LENGTH = 6;
    private static final int MAX_CODE_BASE_LENGTH = 20;
    private static final int MAX_CODE_ATTEMPTS = 8;

    private final OrganizationContract organizationContract;
    private final OnboardingProvisioningService provisioningService;
    private final UserProvisioningContract userProvisioningContract;
    private final SecureRandom secureRandom = new SecureRandom();

    public PublicRegistrationService(OrganizationContract organizationContract,
                                     OnboardingProvisioningService provisioningService,
                                     UserProvisioningContract userProvisioningContract) {
        this.organizationContract = organizationContract;
        this.provisioningService = provisioningService;
        this.userProvisioningContract = userProvisioningContract;
    }

    @Transactional
    public OnboardingDto.RegisterResponse register(OnboardingDto.RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userProvisioningContract.existsByEmail(email)) {
            throw new IllegalArgumentException("An account with this email already exists.");
        }

        String companyName = requireText(request.companyName(), "Company name is required.");
        String adminFullName = requireText(request.adminFullName(), "Your name is required.");

        Long platformActorId = userProvisioningContract.findPlatformActorId()
                .orElseThrow(() -> new IllegalStateException(
                        "The platform administrator account is not seeded; public registration is unavailable."));

        CurrentUserContext.Snapshot previousContext = CurrentUserContext.snapshot();
        try {
            // 1. Create the tenant root as the platform actor so audit columns are valid.
            //    `onboarding_completed_at` stays NULL: this workspace is intentionally
            //    provisioned before the business profile is known.
            CurrentUserContext.set(platformActorId, null);
            String organizationCode = allocateOrganizationCode(companyName);
            OrganizationContract.Created organization = organizationContract.create(
                    new OrganizationContract.CreateCommand(
                            organizationCode, companyName, null, null, null));

            // 2. Reuse the standard first-run provisioning sequence. The customer supplies
            //    the admin email/password, so no generated credential is returned.
            OnboardingProvisioningService.OnboardingResult onboarding =
                    provisioningService.provisionWithAdminProfile(
                            organization.id(), organization.code(), organization.name(),
                            organization.baseCurrency(), null, email, adminFullName,
                            request.password(), null, null);

            return new OnboardingDto.RegisterResponse(
                    organization.id(),
                    organization.code(),
                    organization.name(),
                    onboarding.adminUserId(),
                    onboarding.adminUsername(),
                    email,
                    onboarding.storeId(),
                    onboarding.storeCode());
        } finally {
            CurrentUserContext.restore(previousContext);
        }
    }

    /**
     * Generates "<company slug>-<random suffix>" and retries on the astronomically
     * unlikely collision. The suffix keeps names predictable while guaranteeing that
     * two companies with the same display name can still register.
     */
    private String allocateOrganizationCode(String companyName) {
        String base = slugify(companyName);
        for (int attempt = 0; attempt < MAX_CODE_ATTEMPTS; attempt++) {
            String candidate = base + "-" + randomToken(CODE_SUFFIX_LENGTH);
            if (!organizationContract.existsByCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not allocate a unique organization code. Please retry.");
    }

    private String slugify(String companyName) {
        String normalized = Normalizer.normalize(companyName, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        String slug = normalized.toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.length() > MAX_CODE_BASE_LENGTH) {
            slug = slug.substring(0, MAX_CODE_BASE_LENGTH).replaceAll("-+$", "");
        }
        return slug.isBlank() ? "ORG" : slug;
    }

    private String randomToken(int length) {
        StringBuilder token = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            token.append(CODE_ALPHABET.charAt(secureRandom.nextInt(CODE_ALPHABET.length())));
        }
        return token.toString();
    }

    private String normalizeEmail(String email) {
        String normalized = trimToNull(email);
        if (normalized == null) {
            throw new IllegalArgumentException("Email is required.");
        }
        return normalized.toLowerCase(Locale.ROOT);
    }

    private String requireText(String value, String message) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw new IllegalArgumentException(message);
        }
        return trimmed;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
