package com.none.erp.communication.infrastructure.crypto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IndianPhoneNumberNormalizerTest {
    @Test
    void normalizesLocalAndInternationalIndianNumbersToE164() {
        assertThat(IndianPhoneNumberNormalizer.normalize("98765 43210"))
                .contains("+919876543210");
        assertThat(IndianPhoneNumberNormalizer.normalize("919876543210"))
                .contains("+919876543210");
        assertThat(IndianPhoneNumberNormalizer.normalize("+91-98765-43210"))
                .contains("+919876543210");
    }

    @Test
    void rejectsInvalidAndNonIndianNumbers() {
        assertThat(IndianPhoneNumberNormalizer.normalize("12345")).isEmpty();
        assertThat(IndianPhoneNumberNormalizer.normalize("+12025550123")).isEmpty();
        assertThat(IndianPhoneNumberNormalizer.normalize("+91987654321")).isEmpty();
        assertThat(IndianPhoneNumberNormalizer.normalize(null)).isEmpty();
    }
}
