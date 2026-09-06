package com.none.erp.shared.infrastructure.crypto;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PiiCryptoServiceTest {

    private static String base64Key() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }

    @Test
    void roundtripsPlaintextThroughAesGcm() {
        PiiCryptoService service = new PiiCryptoService(base64Key());

        String email = "customer.tenant+tag@example-long-domain.com";
        String stored = service.encrypt(email);

        assertThat(stored).isNotEqualTo(email);
        // IV is random per value and the envelope is base64 of IV+ct+tag.
        assertThat(Base64.getDecoder().decode(stored)).hasSizeGreaterThan(12);
        assertThat(service.decrypt(stored)).isEqualTo(email);
    }

    @Test
    void encryptUsesFreshIvSoIdenticalPlaintextsDiffer() {
        PiiCryptoService service = new PiiCryptoService(base64Key());

        String first = service.encrypt("+91 9876543210");
        String second = service.encrypt("+91 9876543210");

        assertThat(first).isNotEqualTo(second);
        assertThat(service.decrypt(first)).isEqualTo(service.decrypt(second));
    }

    @Test
    void nullPassesThroughBothDirections() {
        PiiCryptoService service = new PiiCryptoService(base64Key());

        assertThat(service.encrypt(null)).isNull();
        assertThat(service.decrypt(null)).isNull();
    }

    @Test
    void blankKeyRunsInDegradedPlaintextMode() {
        PiiCryptoService service = new PiiCryptoService("   ");

        assertThat(service.isDegraded()).isTrue();
        String email = "plain@example.com";
        assertThat(service.encrypt(email)).isEqualTo(email);
        assertThat(service.decrypt(email)).isEqualTo(email);
    }

    @Test
    void nonBlankKeyOfWrongLengthFailsFast() {
        // A wrong-length key would silently corrupt data: refuse to start.
        assertThatThrownBy(() -> new PiiCryptoService(Base64.getEncoder().encodeToString(new byte[16])))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void decryptPassesLegacyPlaintextThroughUnchanged() {
        PiiCryptoService service = new PiiCryptoService(base64Key());

        // Plain emails/phones are not valid base64.
        assertThat(service.decrypt("john.doe@example.com")).isEqualTo("john.doe@example.com");
        assertThat(service.decrypt("+91 98765 43210")).isEqualTo("+91 98765 43210");
    }

    @Test
    void decryptPassesGarbageCiphertextThroughUnchanged() {
        PiiCryptoService service = new PiiCryptoService(base64Key());

        // Valid base64 but random bytes: the GCM tag check must fail and fall back
        // to the stored value instead of throwing on the read path.
        String garbage = Base64.getEncoder().encodeToString(new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14});
        assertThat(service.decrypt(garbage)).isEqualTo(garbage);

        // Too short to even contain an IV.
        assertThat(service.decrypt("abcd")).isEqualTo("abcd");

        // Not base64 at all.
        assertThat(service.decrypt("!!!not-base64!!!")).isEqualTo("!!!not-base64!!!");
    }

    @Test
    void decryptFallsBackWhenKeyDoesNotMatchTheEncryptingKey() {
        PiiCryptoService first = new PiiCryptoService(base64Key());
        PiiCryptoService second = new PiiCryptoService(base64Key());

        String stored = first.encrypt("secret@value.com");

        // Rotating to an unrelated key must not throw on old rows; the value is
        // returned unchanged (undecryptable, surfaced for re-encryption tooling).
        assertThat(second.decrypt(stored)).isEqualTo(stored);
    }
}
