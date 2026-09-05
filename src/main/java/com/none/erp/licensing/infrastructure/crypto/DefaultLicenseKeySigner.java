package com.none.erp.licensing.infrastructure.crypto;

import com.none.erp.licensing.domain.exception.LicensingExceptions;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Default {@link LicenseKeySigner}: JWS-style compact tokens signed with the configured
 * RSA-4096 or ECDSA key material. Keys arrive as PEM text through the environment
 * ({@code license.signing.*} properties) and are never hardcoded; verification only
 * needs the public key(s), so devices validate licenses fully offline.
 */
@Component
public class DefaultLicenseKeySigner implements LicenseKeySigner {

    private static final Logger log = LoggerFactory.getLogger(DefaultLicenseKeySigner.class);
    private static final String TOKEN_TYPE = "LICENSE";

    private final LicenseSignatureAlgorithm algorithm;
    private final PrivateKey privateKey;
    private final List<PublicKey> verificationKeys;
    private final ObjectMapper objectMapper;

    public DefaultLicenseKeySigner(ObjectMapper objectMapper,
                                   @Value("${license.signing.algorithm:RS256}") String algorithm,
                                   @Value("${license.signing.private-key:}") String privateKeyPem,
                                   @Value("${license.signing.public-key:}") String publicKeyPem,
                                   @Value("${license.signing.previous-public-key:}") String previousPublicKeyPem,
                                   @Value("${license.issuance-enabled:false}") boolean issuanceEnabled) {
        this.objectMapper = objectMapper;
        this.algorithm = parseAlgorithm(algorithm);
        this.privateKey = parsePrivateSigningKey(this.algorithm, privateKeyPem, issuanceEnabled);
        this.verificationKeys = parseVerificationKeys(this.algorithm, publicKeyPem, previousPublicKeyPem);
        log.info("License signing initialized: algorithm {}, issuance {}, verification keys {}",
                this.algorithm, issuanceEnabled ? "enabled" : "disabled", verificationKeys.size());
    }

    @Override
    public LicenseSignatureAlgorithm algorithm() {
        return algorithm;
    }

    @Override
    public PrivateKey privateKey() {
        return privateKey;
    }

    @Override
    public List<PublicKey> verificationKeys() {
        return verificationKeys;
    }

    @Override
    public String sign(String payloadJson) {
        if (privateKey == null) {
            throw new IllegalStateException(
                    "License issuance is not available: no private signing key is configured. "
                            + "Set license.issuance-enabled=true and provide license.signing.private-key "
                            + "(via the LICENSE_SIGNING_PRIVATE_KEY environment variable).");
        }
        try {
            String header = objectMapper.writeValueAsString(Map.of(
                    "alg", algorithm.name(),
                    "typ", TOKEN_TYPE));
            String signingInput = base64Url(header.getBytes(StandardCharsets.UTF_8)) + "."
                    + base64Url(payloadJson.getBytes(StandardCharsets.UTF_8));
            Signature signature = Signature.getInstance(algorithm.jcaSignature());
            signature.initSign(privateKey);
            signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
            return signingInput + "." + base64Url(signature.sign());
        } catch (Exception e) {
            throw new IllegalStateException("Unable to sign license key", e);
        }
    }

    @Override
    public String verify(String token) {
        if (token == null || token.isBlank()) {
            throw new LicensingExceptions.InvalidLicense("License key is empty");
        }
        if (verificationKeys.isEmpty()) {
            throw new LicensingExceptions.InvalidLicense(
                    "No public verification key is configured (license.signing.public-key)");
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new LicensingExceptions.InvalidLicense("License key is malformed");
        }
        try {
            String signingInput = parts[0] + "." + parts[1];
            byte[] signatureBytes = Base64.getUrlDecoder().decode(parts[2]);
            for (PublicKey verificationKey : verificationKeys) {
                Signature signature = Signature.getInstance(algorithm.jcaSignature());
                signature.initVerify(verificationKey);
                signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
                if (signature.verify(signatureBytes)) {
                    return new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
                }
            }
        } catch (LicensingExceptions.InvalidLicense e) {
            throw e;
        } catch (Exception e) {
            throw new LicensingExceptions.InvalidLicense("License key could not be processed");
        }
        throw new LicensingExceptions.InvalidLicense("License key signature is invalid");
    }

    private static LicenseSignatureAlgorithm parseAlgorithm(String value) {
        try {
            return LicenseSignatureAlgorithm.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(
                    "Unsupported license signing algorithm '" + value + "' (supported: RS256, ES384)");
        }
    }

    private static PrivateKey parsePrivateSigningKey(LicenseSignatureAlgorithm algorithm, String pem,
                                                     boolean issuanceEnabled) {
        if (pem == null || pem.isBlank()) {
            if (issuanceEnabled) {
                throw new IllegalStateException(
                        "license.issuance-enabled=true but no license.signing.private-key is configured");
            }
            return null;
        }
        try {
            PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(pemBody(pem));
            PrivateKey privateKey = KeyFactory.getInstance(algorithm.keyFactory()).generatePrivate(spec);
            algorithm.validateKeyType(privateKey);
            return privateKey;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Unable to parse license.signing.private-key", e);
        }
    }

    private static List<PublicKey> parseVerificationKeys(LicenseSignatureAlgorithm algorithm,
                                                         String activePem, String previousPem) {
        List<PublicKey> keys = new ArrayList<>();
        for (String pem : List.of(activePem, previousPem)) {
            if (pem == null || pem.isBlank()) {
                continue;
            }
            try {
                X509EncodedKeySpec spec = new X509EncodedKeySpec(pemBody(pem));
                PublicKey publicKey = KeyFactory.getInstance(algorithm.keyFactory()).generatePublic(spec);
                algorithm.validateKeyStrength(publicKey);
                keys.add(publicKey);
            } catch (IllegalStateException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException("Unable to parse a license.signing public key", e);
            }
        }
        if (keys.isEmpty()) {
            // A deployment that does not use licensing boots fine without keys; the first
            // validation attempt then fails with an explicit error instead of a startup
            // failure, matching the issuance-disabled default.
            log.warn("No license.signing.public-key is configured: license validation is unavailable "
                    + "until LICENSE_SIGNING_PUBLIC_KEY is provided through the environment.");
        }
        return keys;
    }

    private static byte[] pemBody(String pem) {
        // Tolerate PEMs passed through single-line environment variables where newlines
        // arrive as literal backslash-n sequences.
        String body = pem.replace("\\n", "")
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replace("-----BEGIN EC PRIVATE KEY-----", "")
                .replace("-----END EC PRIVATE KEY-----", "")
                .replace("-----BEGIN RSA PRIVATE KEY-----", "")
                .replace("-----END RSA PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        return Base64.getDecoder().decode(body);
    }

    private static String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
