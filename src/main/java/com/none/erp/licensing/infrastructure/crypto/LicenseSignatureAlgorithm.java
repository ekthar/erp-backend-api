package com.none.erp.licensing.infrastructure.crypto;

import java.security.PrivateKey;
import java.security.PublicKey;

/**
 * Signing algorithms supported for offline license keys, mapped to their JCA signature
 * scheme and minimum key strength. RS256 (RSA-4096) is the default; ES384 (ECDSA P-384)
 * is supported for deployments that prefer elliptic-curve keys.
 */
public enum LicenseSignatureAlgorithm {

    RS256("SHA256withRSA", "RSA", 4096),
    ES384("SHA384withECDSA", "EC", 384);

    private final String jcaSignature;
    private final String keyFactory;
    private final int minimumKeyBits;

    LicenseSignatureAlgorithm(String jcaSignature, String keyFactory, int minimumKeyBits) {
        this.jcaSignature = jcaSignature;
        this.keyFactory = keyFactory;
        this.minimumKeyBits = minimumKeyBits;
    }

    public String jcaSignature() {
        return jcaSignature;
    }

    public String keyFactory() {
        return keyFactory;
    }

    public int minimumKeyBits() {
        return minimumKeyBits;
    }

    public void validateKeyStrength(PublicKey publicKey) {
        int bits = switch (this) {
            case RS256 -> ((java.security.interfaces.RSAPublicKey) publicKey).getModulus().bitLength();
            case ES384 -> ((java.security.interfaces.ECPublicKey) publicKey)
                    .getParams().getCurve().getField().getFieldSize();
        };
        if (bits < minimumKeyBits) {
            throw new IllegalStateException(
                    "License signing key is too weak for " + name() + ": " + bits
                            + " bits, minimum " + minimumKeyBits);
        }
    }

    public void validateKeyType(PrivateKey privateKey) {
        if (!privateKey.getAlgorithm().equals(keyFactory)) {
            throw new IllegalStateException(
                    "License signing private key algorithm " + privateKey.getAlgorithm()
                            + " does not match " + keyFactory);
        }
    }
}
