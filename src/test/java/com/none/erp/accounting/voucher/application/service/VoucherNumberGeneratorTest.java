package com.none.erp.accounting.voucher.application.service;

import com.none.erp.accounting.voucher.domain.model.VoucherType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VoucherNumberGeneratorTest {

    private final VoucherNumberGenerator generator = new VoucherNumberGenerator();

    @Test
    void formatsPrefixYearAndFiveDigitCounter() {
        assertThat(generator.generate(VoucherType.CASH_PAYMENT, 2026, 42)).isEqualTo("CP-2026/00042");
    }

    @Test
    void zeroPadsCounterToFiveDigits() {
        assertThat(generator.generate(VoucherType.JOURNAL, 2026, 1)).isEqualTo("JV-2026/00001");
        assertThat(generator.generate(VoucherType.CREDIT_NOTE, 2026, 999)).isEqualTo("CN-2026/00999");
        assertThat(generator.generate(VoucherType.OPENING_BALANCE, 2026, 12345)).isEqualTo("OB-2026/12345");
    }

    @Test
    void counterBeyondFiveDigitsIsNotTruncated() {
        assertThat(generator.generate(VoucherType.CONTRA, 2025, 123456)).isEqualTo("CT-2025/123456");
    }

    @Test
    void usesEveryTypePrefix() {
        assertThat(generator.generate(VoucherType.BANK_PAYMENT, 2026, 7)).startsWith("BP-");
        assertThat(generator.generate(VoucherType.CASH_RECEIPT, 2026, 7)).startsWith("CR-");
        assertThat(generator.generate(VoucherType.BANK_RECEIPT, 2026, 7)).startsWith("BR-");
        assertThat(generator.generate(VoucherType.MULTI_JOURNAL, 2026, 7)).startsWith("MJ-");
        assertThat(generator.generate(VoucherType.DEBIT_NOTE, 2026, 7)).startsWith("DN-");
    }

    @Test
    void rejectsNonPositiveCounter() {
        assertThatThrownBy(() -> generator.generate(VoucherType.JOURNAL, 2026, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("counter must be positive");
        assertThatThrownBy(() -> generator.generate(VoucherType.JOURNAL, 2026, -1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
