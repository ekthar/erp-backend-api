package com.none.erp.licensing.infrastructure.crypto;

import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.List;

/**
 * Port for offline license-key signing and verification.
 *
 * <p>The token is a JWS-style compact string
 * {@code base64url(header).base64url(payloadJson).base64url(signature)} where the signature
 * covers the {@code header.payload} bytes. Verification needs only the public key, so a
 * device can validate a license fully offline.
 */
public interface LicenseKeySigner {

    /**
     * Signs the given license payload JSON. Requires the private signing key, i.e. a
     * deployment with {@code license.issuance-enabled=true} and a configured key.
     */
    String sign(String payloadJson);

    /**
     * Verifies the token signature against the active (then previous, for rotation) public
     * key and returns the payload JSON. Any malformed input, unsupported header, or signature
     * mismatch throws {@link com.none.erp.licensing.domain.exception.LicensingExceptions.InvalidLicense}.
     */
    String verify(String token);

    /** The configured algorithm family and its key material. */
    LicenseSignatureAlgorithm algorithm();

    PrivateKey privateKey();

    List<PublicKey> verificationKeys();
}
