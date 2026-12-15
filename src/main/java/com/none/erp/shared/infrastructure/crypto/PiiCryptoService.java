package com.none.erp.shared.infrastructure.crypto;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Field-level encryption for personally identifiable information (currently the
 * {@code parties.phone}/{@code parties.email} contact columns behind customers and
 * suppliers). Values are sealed with AES-256-GCM using a fresh random 12-byte IV per
 * value; the stored form is {@code base64( IV || ciphertext || tag )} so a single
 * column holds everything and no second "IV" column is needed.
 *
 * <p><b>Key management.</b> The 256-bit key is supplied base64-encoded through
 * {@code security.pii.encryption-key} (environment variable {@code PII_ENCRYPTION_KEY}).
 * Production MUST configure a real 32-byte key: without it no ciphertext can be
 * decrypted, so a key loss is unrecoverable for the affected rows.
 *
 * <p><b>Degraded mode.</b> When the property is blank the service logs a warning once
 * at startup and runs in DEGRADED mode: {@link #encrypt} returns the plaintext
 * unchanged and {@link #decrypt} is the identity. This exists so local development and
 * CI do not require a key; prod deployments are expected to set the key (a startup
 * guard should assert it there). Degraded mode still writes values that decrypt()
 * passes through, so switching the key on later simply starts encrypting new writes.
 *
 * <p><b>Legacy plaintext.</b> Rows written before encryption carry raw plaintext. Since
 * neither the storage format nor the column type distinguishes them from ciphertext,
 * {@link #decrypt} validates the envelope: any value that is not strict base64, is too
 * short to contain an IV, or fails the GCM authentication tag check is returned
 * unchanged. New writes always encrypt.
 */
@Service
public class PiiCryptoService {

    private static final Logger log = LoggerFactory.getLogger(PiiCryptoService.class);

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int KEY_BYTES = 32;

    private final SecretKey key;
    private final boolean degraded;
    private final SecureRandom secureRandom = new SecureRandom();

    public PiiCryptoService(@Value("${security.pii.encryption-key:}") String base64Key) {
        if (base64Key == null || base64Key.isBlank()) {
            this.key = null;
            this.degraded = true;
            // Warned exactly once, at startup: every encrypted write before this is a
            // plaintext PII row, which operators must know about.
            log.warn("security.pii.encryption-key is not configured — PII fields (customer/supplier "
                    + "phone and email) will be stored and returned as PLAINTEXT (DEGRADED mode). "
                    + "Set PII_ENCRYPTION_KEY (base64, 32 bytes) in every non-local environment.");
            return;
        }
        byte[] raw = Base64.getDecoder().decode(base64Key.trim());
        if (raw.length != KEY_BYTES) {
            throw new IllegalStateException("security.pii.encryption-key must decode to exactly "
                    + KEY_BYTES + " bytes for AES-256 (got " + raw.length + ")");
        }
        this.key = new SecretKeySpec(raw, "AES");
        this.degraded = false;
    }

    /**
     * Seals a PII value. {@code null} passes through as {@code null}; in DEGRADED mode the
     * plaintext is returned unchanged. Otherwise the result is base64(IV || GCM ciphertext).
     */
    public String encrypt(String plaintext) {
        if (plaintext == null) {
            return null;
        }
        if (degraded) {
            return plaintext;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] envelope = new byte[iv.length + ciphertext.length];
            System.arraycopy(iv, 0, envelope, 0, iv.length);
            System.arraycopy(ciphertext, 0, envelope, iv.length, ciphertext.length);
            return Base64.getEncoder().encodeToString(envelope);
        } catch (GeneralSecurityException e) {
            // Encryption failing is a deployment/configuration problem, not a per-value
            // condition: writing plaintext silently would defeat the whole feature.
            throw new IllegalStateException("PII encryption failed", e);
        }
    }

    /**
     * Opens a stored PII value. {@code null} passes through as {@code null}. A value that
     * is not a valid envelope — legacy plaintext, truncated garbage, or a value encrypted
     * with a different key — is returned unchanged instead of throwing, so reads never
     * break on historical data.
     */
    public String decrypt(String stored) {
        if (stored == null) {
            return null;
        }
        if (degraded) {
            return stored;
        }
        try {
            byte[] envelope = Base64.getDecoder().decode(stored);
            if (envelope.length <= IV_BYTES) {
                // Cannot contain an IV plus any ciphertext: legacy plaintext.
                return stored;
            }
            GCMParameterSpec spec = new GCMParameterSpec(TAG_BITS, envelope, 0, IV_BYTES);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, spec);
            byte[] plaintext = cipher.doFinal(envelope, IV_BYTES, envelope.length - IV_BYTES);
            return new String(plaintext, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            // Not base64, wrong length, or GCM tag mismatch (e.g. legacy plaintext that
            // happens to be valid base64). Return the stored value as-is.
            return stored;
        }
    }

    /** True when running without a configured key (plaintext storage). Exposed for tests/ops. */
    public boolean isDegraded() {
        return degraded;
    }
}
