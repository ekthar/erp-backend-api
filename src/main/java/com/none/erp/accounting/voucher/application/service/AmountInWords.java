package com.none.erp.accounting.voucher.application.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure English amount-in-words helper for INR amounts, used on the printable voucher
 * view. Follows the Indian numbering system (crore / lakh / thousand / hundred) and
 * renders two-decimal paise, e.g. 123456.78 -> "Rupees One Lakh Twenty Three Thousand
 * Four Hundred Fifty Six and Paise Seventy Eight Only".
 */
public final class AmountInWords {

    private static final String[] BELOW_TWENTY = {
            "Zero", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
            "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
            "Seventeen", "Eighteen", "Nineteen"
    };
    private static final String[] TENS = {
            "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    };

    private AmountInWords() { }

    /**
     * Renders an INR amount in English words. The input must be non-negative and carry
     * at most two decimal places (voucher amounts are NUMERIC(18,2)).
     */
    public static String format(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("Amount must not be null");
        }
        BigDecimal normalized = amount.setScale(2, RoundingMode.HALF_UP);
        if (normalized.signum() < 0) {
            throw new IllegalArgumentException("Negative amounts are not supported: " + amount);
        }
        long rupees = normalized.longValue();
        int paise = normalized.remainder(BigDecimal.ONE).movePointRight(2).intValueExact();

        if (rupees == 0 && paise == 0) {
            return "Zero Only";
        }
        StringBuilder words = new StringBuilder();
        if (rupees > 0) {
            words.append("Rupees ").append(numberToWords(rupees));
        }
        if (paise > 0) {
            if (rupees > 0) {
                words.append(" and ");
            }
            words.append("Paise ").append(numberToWords(paise));
        }
        return words.append(" Only").toString();
    }

    /** Renders a non-negative integer (below 1000 crore) in English words. */
    private static String numberToWords(long value) {
        if (value < 0) {
            throw new IllegalArgumentException("Negative numbers are not supported: " + value);
        }
        if (value < 20) {
            return BELOW_TWENTY[(int) value];
        }
        StringBuilder words = new StringBuilder();
        long remaining = value;
        if (remaining >= 10_000_000L) { // crore
            words.append(numberToWords(remaining / 10_000_000L)).append(" Crore");
            remaining %= 10_000_000L;
        }
        if (remaining >= 100_000L) { // lakh
            appendWord(words, numberToWords(remaining / 100_000L) + " Lakh");
            remaining %= 100_000L;
        }
        if (remaining >= 1_000L) {
            appendWord(words, numberToWords(remaining / 1_000L) + " Thousand");
            remaining %= 1_000L;
        }
        if (remaining >= 100L) {
            appendWord(words, numberToWords(remaining / 100L) + " Hundred");
            remaining %= 100L;
        }
        if (remaining >= 20) {
            appendWord(words, TENS[(int) (remaining / 10)]);
            if (remaining % 10 > 0) {
                appendWord(words, BELOW_TWENTY[(int) (remaining % 10)]);
            }
        } else if (remaining > 0) {
            appendWord(words, BELOW_TWENTY[(int) remaining]);
        }
        return words.toString();
    }

    private static void appendWord(StringBuilder words, String word) {
        if (!words.isEmpty() && words.charAt(words.length() - 1) != ' ') {
            words.append(' ');
        }
        words.append(word);
    }
}
