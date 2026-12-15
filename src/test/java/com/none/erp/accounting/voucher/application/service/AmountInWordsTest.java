package com.none.erp.accounting.voucher.application.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AmountInWordsTest {

    @Test
    void zeroAmountsRenderAsZeroOnly() {
        assertThat(AmountInWords.format(new BigDecimal("0.00"))).isEqualTo("Zero Only");
        assertThat(AmountInWords.format(BigDecimal.ZERO)).isEqualTo("Zero Only");
    }

    @Test
    void singleUnitsRenderRupeesOnly() {
        assertThat(AmountInWords.format(new BigDecimal("1"))).isEqualTo("Rupees One Only");
        assertThat(AmountInWords.format(new BigDecimal("15"))).isEqualTo("Rupees Fifteen Only");
        assertThat(AmountInWords.format(new BigDecimal("19"))).isEqualTo("Rupees Nineteen Only");
    }

    @Test
    void tensAndHundredsRenderCorrectly() {
        assertThat(AmountInWords.format(new BigDecimal("20"))).isEqualTo("Rupees Twenty Only");
        assertThat(AmountInWords.format(new BigDecimal("47"))).isEqualTo("Rupees Forty Seven Only");
        assertThat(AmountInWords.format(new BigDecimal("100"))).isEqualTo("Rupees One Hundred Only");
        assertThat(AmountInWords.format(new BigDecimal("316"))).isEqualTo("Rupees Three Hundred Sixteen Only");
        assertThat(AmountInWords.format(new BigDecimal("999"))).isEqualTo("Rupees Nine Hundred Ninety Nine Only");
    }

    @Test
    void thousandsRenderCorrectly() {
        assertThat(AmountInWords.format(new BigDecimal("1000"))).isEqualTo("Rupees One Thousand Only");
        assertThat(AmountInWords.format(new BigDecimal("25040")))
                .isEqualTo("Rupees Twenty Five Thousand Forty Only");
    }

    @Test
    void indianLakhAndCroreScalesRenderCorrectly() {
        assertThat(AmountInWords.format(new BigDecimal("100000"))).isEqualTo("Rupees One Lakh Only");
        assertThat(AmountInWords.format(new BigDecimal("123456")))
                .isEqualTo("Rupees One Lakh Twenty Three Thousand Four Hundred Fifty Six Only");
        assertThat(AmountInWords.format(new BigDecimal("10000000"))).isEqualTo("Rupees One Crore Only");
        assertThat(AmountInWords.format(new BigDecimal("123456789")))
                .isEqualTo("Rupees Twelve Crore Thirty Four Lakh Fifty Six Thousand Seven Hundred Eighty Nine Only");
    }

    @Test
    void paiseAreRenderedWithIndianSuffix() {
        assertThat(AmountInWords.format(new BigDecimal("0.05"))).isEqualTo("Paise Five Only");
        assertThat(AmountInWords.format(new BigDecimal("25.5")))
                .isEqualTo("Rupees Twenty Five and Paise Fifty Only");
        assertThat(AmountInWords.format(new BigDecimal("123456.78")))
                .isEqualTo("Rupees One Lakh Twenty Three Thousand Four Hundred Fifty Six and Paise Seventy Eight Only");
    }

    @Test
    void amountsAreRoundedHalfUpToTwoDecimals() {
        assertThat(AmountInWords.format(new BigDecimal("1.005"))).isEqualTo("Rupees One and Paise One Only");
        assertThat(AmountInWords.format(new BigDecimal("10.129"))).isEqualTo("Rupees Ten and Paise Thirteen Only");
    }

    @Test
    void rejectsNullAndNegativeAmounts() {
        assertThatThrownBy(() -> AmountInWords.format(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not be null");
        assertThatThrownBy(() -> AmountInWords.format(new BigDecimal("-1.00")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Negative");
    }
}
