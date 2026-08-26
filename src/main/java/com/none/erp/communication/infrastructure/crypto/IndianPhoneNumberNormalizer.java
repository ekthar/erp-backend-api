package com.none.erp.communication.infrastructure.crypto;

import java.util.Optional;

public final class IndianPhoneNumberNormalizer {
    private IndianPhoneNumberNormalizer() {
    }

    public static Optional<String> normalize(String rawPhoneNumber) {
        if (rawPhoneNumber == null || rawPhoneNumber.isBlank()) {
            return Optional.empty();
        }
        String digits = rawPhoneNumber.trim().replaceAll("[\\s()-]", "");
        if (digits.startsWith("+91")) {
            digits = digits.substring(3);
        } else if (digits.startsWith("91") && digits.length() == 12) {
            digits = digits.substring(2);
        }
        if (!digits.matches("[6-9][0-9]{9}")) {
            return Optional.empty();
        }
        return Optional.of("+91" + digits);
    }
}
