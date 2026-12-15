package com.none.erp.licensing.infrastructure.crypto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.none.erp.licensing.domain.exception.LicensingExceptions;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Round-trip and tamper resistance of the offline license key format. Key pairs are
 * generated in-test; no key material is ever committed.
 */
class LicenseKeySignerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Test
    void rsa4096SignAndVerifyRoundTripsThePayload() throws Exception {
        KeyPair keyPair = generateRsa(4096);
        DefaultLicenseKeySigner signer = new DefaultLicenseKeySigner(MAPPER, "RS256",
                pemPrivate(keyPair), pemPublic(keyPair), "", true);

        String payload = "{\"licenseId\":\"L-1\",\"planCode\":\"PRO\"}";
        String token = signer.sign(payload);

        assertThat(token.split("\\.")).hasSize(3);
        assertThat(signer.verify(token)).isEqualTo(payload);
        // Minimum strength is enforced on the verification key.
        assertThat(((RSAPublicKey) signer.verificationKeys().getFirst()).getModulus().bitLength()).isEqualTo(4096);
    }

    @Test
    void ecdsaP384SignAndVerifyRoundTripsThePayload() throws Exception {
        KeyPair keyPair = generateEc();
        DefaultLicenseKeySigner signer = new DefaultLicenseKeySigner(MAPPER, "ES384",
                pemPrivate(keyPair), pemPublic(keyPair), "", true);

        String token = signer.sign("{\"planCode\":\"FREE\"}");
        assertThat(signer.verify(token)).isEqualTo("{\"planCode\":\"FREE\"}");
        assertThat(((ECPublicKey) signer.verificationKeys().getFirst()).getParams().getCurve()
                .getField().getFieldSize()).isEqualTo(384);
    }

    @Test
    void aTamperedPayloadIsRejected() throws Exception {
        KeyPair keyPair = generateRsa(4096);
        DefaultLicenseKeySigner signer = new DefaultLicenseKeySigner(MAPPER, "RS256",
                pemPrivate(keyPair), pemPublic(keyPair), "", true);

        String[] parts = signer.sign("{\"planCode\":\"PRO\"}").split("\\.");
        String tamperedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"planCode\":\"ENTERPRISE\"}".getBytes());
        String tampered = parts[0] + "." + tamperedPayload + "." + parts[2];

        assertThatThrownBy(() -> signer.verify(tampered))
                .isInstanceOf(LicensingExceptions.InvalidLicense.class)
                .hasMessageContaining("signature is invalid");
    }

    @Test
    void aKeySignedByAnotherIssuerIsRejected() throws Exception {
        KeyPair issuerKeys = generateRsa(4096);
        KeyPair otherKeys = generateRsa(4096);
        DefaultLicenseKeySigner signer = new DefaultLicenseKeySigner(MAPPER, "RS256",
                pemPrivate(issuerKeys), pemPublic(otherKeys), "", false);

        String token = new DefaultLicenseKeySigner(MAPPER, "RS256",
                pemPrivate(issuerKeys), pemPublic(issuerKeys), "", true).sign("{}");

        assertThatThrownBy(() -> signer.verify(token))
                .isInstanceOf(LicensingExceptions.InvalidLicense.class);
    }

    @Test
    void aPreviousPublicKeyStillVerifiesDuringRotation() throws Exception {
        KeyPair activeKeys = generateRsa(4096);
        KeyPair previousKeys = generateRsa(4096);
        DefaultLicenseKeySigner signer = new DefaultLicenseKeySigner(MAPPER, "RS256",
                pemPrivate(activeKeys), pemPublic(activeKeys), pemPublic(previousKeys), false);

        String legacyToken = new DefaultLicenseKeySigner(MAPPER, "RS256",
                pemPrivate(previousKeys), pemPublic(previousKeys), "", true).sign("{\"old\":true}");

        assertThat(signer.verify(legacyToken)).isEqualTo("{\"old\":true}");
    }

    @Test
    void issuanceWithoutAPrivateKeyFailsFastAtStartup() throws Exception {
        KeyPair keyPair = generateRsa(4096);
        assertThatThrownBy(() -> new DefaultLicenseKeySigner(MAPPER, "RS256",
                "", pemPublic(keyPair), "", true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no license.signing.private-key is configured");

        // With issuance disabled the missing private key is fine and signing is still
        // refused at the point of use.
        DefaultLicenseKeySigner signer = new DefaultLicenseKeySigner(MAPPER, "RS256",
                "", pemPublic(keyPair), "", false);
        assertThatThrownBy(() -> signer.sign("{}"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("issuance is not available");
    }

    @Test
    void weakKeysAreRejectedAtStartup() throws Exception {
        KeyPair weakKeys = generateRsa(2048);
        assertThatThrownBy(() -> new DefaultLicenseKeySigner(MAPPER, "RS256",
                pemPrivate(weakKeys), pemPublic(weakKeys), "", false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("too weak");
    }

    @Test
    void aDeploymentWithoutKeysBootsButCannotValidate() {
        // No keys configured: the signer boots (licensing simply unused) but validation
        // fails explicitly instead of the application refusing to start.
        DefaultLicenseKeySigner signer = new DefaultLicenseKeySigner(MAPPER, "RS256", "", "", "", false);
        assertThat(signer.verificationKeys()).isEmpty();
        assertThatThrownBy(() -> signer.verify("any.token.here"))
                .isInstanceOf(LicensingExceptions.InvalidLicense.class)
                .hasMessageContaining("No public verification key is configured");
    }

    private static KeyPair generateRsa(int bits) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(bits);
        return generator.generateKeyPair();
    }

    private static KeyPair generateEc() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(384);
        return generator.generateKeyPair();
    }

    private static String pemPrivate(KeyPair keyPair) {
        return "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(keyPair.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----";
    }

    private static String pemPublic(KeyPair keyPair) {
        return "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(keyPair.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----";
    }
}
