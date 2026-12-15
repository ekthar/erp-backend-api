package com.none.erp.barcode.infrastructure.barcode;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Code128EncoderTest {

    @Test
    void encodesKnownVectorForSingleDigit() {
        // "0": START_B(104) + '0'(48-32=16), checksum (104 + 16*1) mod 103 = 17, STOP(106).
        assertThat(Code128Encoder.symbolValues("0")).containsExactly(104, 16, 17, 106);
    }

    @Test
    void encodesKnownVectorForLetter() {
        assertThat(Code128Encoder.symbolValues("A")).containsExactly(104, 33, 34, 106);
    }

    @Test
    void computesWeightedChecksum() {
        // 'A'(33)*1 + 'B'(34)*2 + 'C'(35)*3 + 104 = 310 -> 310 mod 103 = 1.
        assertThat(Code128Encoder.symbolValues("ABC")).containsExactly(104, 33, 34, 35, 1, 106);
    }

    @Test
    void bitSequenceStartsWithStartPatternAndEndsWithStopPattern() {
        String bits = Code128Encoder.encode("0");

        assertThat(bits).startsWith("11010010000").endsWith("1100011101011");
        // START + data + checksum patterns (11 modules each) + 13-module stop.
        assertThat(bits).hasSize(3 * 11 + 13);
    }

    @Test
    void bitSequenceLengthFollowsSymbolCount() {
        assertThat(Code128Encoder.encode("HELLO")).hasSize(7 * 11 + 13);
        assertThat(Code128Encoder.encode("4006381333931")).hasSize(15 * 11 + 13);
    }

    @Test
    void everyDataPatternHasCanonicalElevenModuleShape() {
        // Patterns 0-105 (data values, start codes); the 13-module stop pattern is separate.
        assertThat(Code128Encoder.PATTERNS).hasSize(106);
        for (int i = 0; i <= 105; i++) {
            String pattern = Code128Encoder.PATTERNS[i];
            assertThat(pattern).as("pattern %d", i).hasSize(11);
            assertThat(pattern).as("pattern %d", i).startsWith("1").endsWith("0");
            // Data symbols and start symbols have exactly 3 bars and 3 spaces (6 runs).
            int transitions = 0;
            for (int j = 1; j < pattern.length(); j++) {
                if (pattern.charAt(j) != pattern.charAt(j - 1)) {
                    transitions++;
                }
            }
            assertThat(transitions).as("pattern %d", i).isEqualTo(5);
        }
    }

    @Test
    void rejectsEmptyText() {
        assertThatThrownBy(() -> Code128Encoder.encode(""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not be empty");
    }

    @Test
    void rejectsNonPrintableAscii() {
        assertThatThrownBy(() -> Code128Encoder.encode("A\nB"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Code128-B");
    }

    @Test
    void rejectsNonAsciiCharacters() {
        assertThatThrownBy(() -> Code128Encoder.encode("PÂTÉ"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Code128-B");
    }

    @Test
    void acceptsFullPrintableAsciiRange() {
        StringBuilder all = new StringBuilder();
        for (int c = 32; c <= 126; c++) {
            all.append((char) c);
        }
        assertThatCode(() -> Code128Encoder.encode(all.toString())).doesNotThrowAnyException();
    }
}
