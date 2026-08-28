package com.none.erp.auth.application.service;

import com.none.erp.communication.infrastructure.crypto.TokenHasher;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * Single-responsibility one-time-password helper. One method generates a cryptographically
 * random fixed-length numeric OTP; one method hashes a code with SHA-256 (delegating to the
 * shared {@link TokenHasher} used by password-reset and import-commit tokens so hashing is not
 * reinvented). The raw code is never persisted; only its hash is stored.
 */
@Service
public class OtpCodeService {

    /** Fixed OTP length in digits. */
    public static final int OTP_LENGTH = 6;

    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * Generates a cryptographically random numeric OTP of exactly {@link #OTP_LENGTH} digits.
     * Leading zeros are preserved by zero-padding.
     */
    public String generateCode() {
        int bound = (int) Math.pow(10, OTP_LENGTH);
        int value = secureRandom.nextInt(bound);
        return String.format("%0" + OTP_LENGTH + "d", value);
    }

    /**
     * Hashes a code with SHA-256, returning the lowercase hex digest. Deterministic: the same
     * input always yields the same hash, and the hash differs from the raw code.
     */
    public String hashCode(String code) {
        return TokenHasher.sha256(code);
    }

    /**
     * Compares two SHA-256 hex hashes in constant time using {@link MessageDigest#isEqual},
     * so a mismatch position cannot be inferred from timing. Null-safe: a null hash never matches.
     */
    public boolean hashesMatch(String hashA, String hashB) {
        if (hashA == null || hashB == null) {
            return false;
        }
        return MessageDigest.isEqual(
                hashA.getBytes(StandardCharsets.UTF_8),
                hashB.getBytes(StandardCharsets.UTF_8));
    }
}
