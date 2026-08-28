package com.none.erp.auth.application.service;

import com.none.erp.communication.infrastructure.crypto.TokenHasher;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OtpCodeServiceTest {

    private final OtpCodeService service = new OtpCodeService();

    @Test
    void generateCodeReturnsFixedLengthNumericString() {
        for (int i = 0; i < 500; i++) {
            String code = service.generateCode();
            assertThat(code).hasSize(OtpCodeService.OTP_LENGTH);
            assertThat(code).containsOnlyDigits();
        }
    }

    @Test
    void generateCodeProducesVaryingValues() {
        String first = service.generateCode();
        boolean sawDifferent = false;
        for (int i = 0; i < 50 && !sawDifferent; i++) {
            if (!service.generateCode().equals(first)) {
                sawDifferent = true;
            }
        }
        assertThat(sawDifferent).isTrue();
    }

    @Test
    void hashCodeIsDeterministicAndMatchesSharedHasher() {
        String hashA = service.hashCode("123456");
        String hashB = service.hashCode("123456");
        assertThat(hashA).isEqualTo(hashB);
        assertThat(hashA).isEqualTo(TokenHasher.sha256("123456"));
    }

    @Test
    void hashCodeDiffersFromRawCodeAndIsSha256Hex() {
        String code = "654321";
        String hash = service.hashCode(code);
        assertThat(hash).isNotEqualTo(code);
        assertThat(hash).hasSize(64);
        assertThat(hash).matches("[0-9a-f]{64}");
    }

    @Test
    void hashCodeDiffersForDifferentInputs() {
        assertThat(service.hashCode("000000")).isNotEqualTo(service.hashCode("000001"));
    }

    @Test
    void hashesMatchReturnsTrueForEqualHashes() {
        String hash = service.hashCode("123456");
        assertThat(service.hashesMatch(hash, service.hashCode("123456"))).isTrue();
    }

    @Test
    void hashesMatchReturnsFalseForDifferentHashes() {
        assertThat(service.hashesMatch(service.hashCode("123456"), service.hashCode("654321"))).isFalse();
    }

    @Test
    void hashesMatchIsNullSafeAndNeverMatchesNull() {
        String hash = service.hashCode("123456");
        assertThat(service.hashesMatch(null, hash)).isFalse();
        assertThat(service.hashesMatch(hash, null)).isFalse();
        assertThat(service.hashesMatch(null, null)).isFalse();
    }
}
