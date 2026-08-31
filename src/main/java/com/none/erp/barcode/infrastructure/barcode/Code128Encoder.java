package com.none.erp.barcode.infrastructure.barcode;

/**
 * Code 128 (subset B) encoder producing the raw black/white module sequence of a barcode,
 * including the start symbol, the mod-103 checksum symbol, and the stop pattern. Output format:
 * one char per module, '1' = bar, '0' = space.
 */
public final class Code128Encoder {

    private static final int START_B = 104;
    private static final int STOP = 106;
    private static final String STOP_PATTERN = "1100011101011";

    /** Standard Code 128 symbol patterns; indexes 0-102 are data values, 103-105 starts, 106 stop. */
    static final String[] PATTERNS = {
            "11011001100", "11001101100", "11001100110", "10010011000", "10010001100",
            "10001001100", "10011001000", "10011000100", "10001100100", "11001001000",
            "11001000100", "11000100100", "10110011100", "10011011100", "10011001110",
            "10111001100", "10011101100", "10011100110", "11001110010", "11001011100",
            "11001001110", "11011100100", "11001110100", "11101101110", "11101001100",
            "11100101100", "11100100110", "11101100100", "11100110100", "11100110010",
            "11011011000", "11011000110", "11000110110", "10100011000", "10001011000",
            "10001000110", "10110001000", "10001101000", "10001100010", "11010001000",
            "11000101000", "11000100010", "10110111000", "10110001110", "10001101110",
            "10111011000", "10111000110", "10001110110", "11101110110", "11010001110",
            "11000101110", "11011101000", "11011100010", "11011101110", "11101011000",
            "11101000110", "11100010110", "11101101000", "11101100010", "11100011010",
            "11101111010", "11001000010", "11110001010", "10100110000", "10100001100",
            "10010110000", "10010000110", "10000101100", "10000100110", "10110010000",
            "10110000100", "10011010000", "10011000010", "10000110100", "10000110010",
            "11000010010", "11001010000", "11110111010", "11000010100", "10001111010",
            "10100111100", "10010111100", "10010011110", "10111100100", "10011110100",
            "10011110010", "11110100100", "11110010100", "11110010010", "11011011110",
            "11011110110", "11110110110", "10101111000", "10100011110", "10001011110",
            "10111101000", "10111100010", "11110101000", "11110100010", "10111011110",
            "10111101110", "11101011110", "11110101110",
            "11010000100", "11010010000", "11010011100"
    };

    private Code128Encoder() {
    }

    /**
     * Returns the Code 128-B symbol values for the text: start symbol, one value per character,
     * the checksum symbol, and the stop symbol.
     */
    public static int[] symbolValues(String text) {
        validate(text);
        int[] values = new int[text.length() + 3];
        values[0] = START_B;
        int checksum = START_B;
        for (int i = 0; i < text.length(); i++) {
            int value = text.charAt(i) - 32;
            values[i + 1] = value;
            checksum += value * (i + 1);
        }
        values[values.length - 2] = checksum % 103;
        values[values.length - 1] = STOP;
        return values;
    }

    public static String encode(String text) {
        int[] values = symbolValues(text);
        StringBuilder bits = new StringBuilder(values.length * 11 + 2);
        for (int i = 0; i < values.length; i++) {
            bits.append(i == values.length - 1 ? STOP_PATTERN : PATTERNS[values[i]]);
        }
        return bits.toString();
    }

    private static void validate(String text) {
        if (text == null || text.isEmpty()) {
            throw new IllegalArgumentException("Barcode text must not be empty");
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 32 || c > 126) {
                throw new IllegalArgumentException(
                        "Code128-B supports only printable ASCII 32-126; found code point " + (int) c);
            }
        }
    }
}
