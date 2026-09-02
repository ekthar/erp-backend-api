package com.none.erp.tax.domain.model;

import java.util.Locale;
import java.util.Set;

/**
 * Authoritative set of GST state codes (India, two-digit numeric codes as used on GSTINs and
 * in e-invoice payloads). State comparisons that drive the intra/inter-state CGST+SGST vs IGST
 * decision must only run against these canonical codes: comparing raw client input allows a
 * non-canonical spelling of the same state to silently flip CGST+SGST into IGST.
 */
public final class GstStateCodes {

    private GstStateCodes() {}

    /** Canonical two-digit GST state codes (01-38 plus 97 Other Territory). */
    private static final Set<String> CODES = Set.of(
            "01", "02", "03", "04", "05", "06", "07", "08", "09", "10",
            "11", "12", "13", "14", "15", "16", "17", "18", "19", "20",
            "21", "22", "23", "24", "25", "26", "27", "29", "30", "31",
            "32", "33", "34", "35", "36", "37", "38", "97");

    /**
     * Normalizes a state code to its canonical form (trimmed, zero-padded where numeric).
     *
     * @throws IllegalArgumentException when the value is not a known GST state code
     */
    public static String canonical(String stateCode) {
        if (stateCode == null || stateCode.isBlank()) {
            throw new IllegalArgumentException("GST state code is required");
        }
        String normalized = stateCode.trim().toUpperCase(Locale.ROOT);
        if (normalized.matches("[0-9]{1,2}")) {
            normalized = String.format("%02d", Integer.parseInt(normalized));
        }
        if (!CODES.contains(normalized)) {
            throw new IllegalArgumentException("Unknown GST state code: " + stateCode.trim());
        }
        return normalized;
    }
}
