package com.none.erp.accounting.voucher.application.service;

import com.none.erp.accounting.voucher.application.dto.VoucherDto;
import com.none.erp.accounting.voucher.domain.exception.VoucherExceptions;
import com.none.erp.accounting.voucher.domain.model.VoucherType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VoucherValidationServiceTest {

    private static final Long CASH = 101L;
    private static final Long BANK = 102L;
    private static final Long EXPENSE = 501L;
    private static final Long INCOME = 401L;

    private final VoucherValidationService service = new VoucherValidationService();

    private static VoucherDto.VoucherLineRequest line(Long accountId, String debit, String credit) {
        return new VoucherDto.VoucherLineRequest(accountId, amount(debit), amount(credit),
                null, null, null, null, null);
    }

    private static BigDecimal amount(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    private static VoucherDto.CreateVoucherRequest request(String type, Long cashBankAccountId,
                                                           List<VoucherDto.VoucherLineRequest> lines) {
        return new VoucherDto.CreateVoucherRequest(type, LocalDate.of(2026, 9, 6), null,
                cashBankAccountId, null, null, "Test voucher", false, null, null, lines);
    }

    // --- Free-form types ------------------------------------------------------

    @Test
    void journalAcceptsFreeBalancedLinesWithoutCashAccount() {
        VoucherValidationService.ValidatedVoucher result = service.validate("journal",
                request("JOURNAL", null, List.of(line(EXPENSE, "100", null), line(INCOME, null, "100"))));

        assertThat(result.type()).isEqualTo(VoucherType.JOURNAL);
        assertThat(result.lines()).hasSize(2);
    }

    @Test
    void journalAcceptsOptionalCashBankAccount() {
        VoucherValidationService.ValidatedVoucher result = service.validate("JOURNAL",
                request("JOURNAL", CASH, List.of(line(EXPENSE, "50", null), line(INCOME, null, "50"))));

        assertThat(result.type()).isEqualTo(VoucherType.JOURNAL);
    }

    @Test
    void openingBalanceParsesToObPrefixType() {
        VoucherValidationService.ValidatedVoucher result = service.validate("OPENING_BALANCE",
                request("OPENING_BALANCE", null, List.of(line(CASH, "500", null), line(INCOME, null, "500"))));

        assertThat(result.type()).isEqualTo(VoucherType.OPENING_BALANCE);
        assertThat(result.type().prefix()).isEqualTo("OB");
    }

    @Test
    void unknownTypeIsRejected() {
        assertThatThrownBy(() -> service.validate("VOUCHER",
                request("VOUCHER", null, List.of(line(EXPENSE, "10", null), line(INCOME, null, "10")))))
                .isInstanceOf(VoucherExceptions.InvalidVoucher.class)
                .hasMessageContaining("Unknown voucher type");
    }

    @Test
    void multiJournalAndNotesAreAcceptedAsFreeForm() {
        for (String type : new String[] {"MULTI_JOURNAL", "DEBIT_NOTE", "CREDIT_NOTE"}) {
            VoucherValidationService.ValidatedVoucher result = service.validate(type,
                    request(type, null, List.of(line(EXPENSE, "10", null), line(INCOME, null, "10"))));
            assertThat(result.type().name()).isEqualTo(type);
        }
    }

    // --- Cheque number and excess/shortage guards ------------------------------

    @Test
    void chequeNumberIsRejectedForNonBankTypes() {
        assertThatThrownBy(() -> service.validate("CASH_PAYMENT",
                new VoucherDto.CreateVoucherRequest("CASH_PAYMENT", LocalDate.of(2026, 9, 6), null,
                        CASH, null, "CH-1", null, false, null, null,
                        List.of(line(EXPENSE, "10", null), line(CASH, null, "10")))))
                .isInstanceOf(VoucherExceptions.InvalidVoucher.class)
                .hasMessageContaining("Cheque number");
    }

    @Test
    void chequeNumberIsAcceptedForBankTypes() {
        for (String type : new String[] {"BANK_PAYMENT", "BANK_RECEIPT"}) {
            List<VoucherDto.VoucherLineRequest> lines = "BANK_PAYMENT".equals(type)
                    ? List.of(line(EXPENSE, "10", null), line(BANK, null, "10"))
                    : List.of(line(BANK, "10", null), line(INCOME, null, "10"));
            assertThat(service.validate(type, request(type, BANK, lines)).type().name()).isEqualTo(type);
        }
    }

    @Test
    void excessShortageIsRejectedForNonContraTypes() {
        assertThatThrownBy(() -> service.validate("JOURNAL",
                new VoucherDto.CreateVoucherRequest("JOURNAL", LocalDate.of(2026, 9, 6), null,
                        null, null, null, null, false, EXPENSE, amount("5"),
                        List.of(line(EXPENSE, "10", null), line(INCOME, null, "10")))))
                .isInstanceOf(VoucherExceptions.InvalidVoucher.class)
                .hasMessageContaining("Excess/shortage");
    }

    @Test
    void contraAppendsExcessShortageDebitLine() {
        VoucherValidationService.ValidatedVoucher result = service.validate("CONTRA",
                new VoucherDto.CreateVoucherRequest("CONTRA", LocalDate.of(2026, 9, 6), null,
                        CASH, null, null, null, false, EXPENSE, amount("20"),
                        new ArrayList<>(List.of(line(CASH, "80", null), line(INCOME, null, "100")))));

        assertThat(result.lines()).hasSize(3);
        VoucherDto.VoucherLineRequest extra = result.lines().get(2);
        assertThat(extra.accountId()).isEqualTo(EXPENSE);
        assertThat(extra.debit()).isEqualByComparingTo("20");
        assertThat(extra.narration()).contains("Excess/shortage");
    }

    // --- Cash payment -----------------------------------------------------------

    @Test
    void cashPaymentWithSingleCreditOnCashAccountIsValid() {
        VoucherValidationService.ValidatedVoucher result = service.validate("CASH_PAYMENT",
                request("CASH_PAYMENT", CASH, List.of(line(EXPENSE, "100", null), line(CASH, null, "100"))));

        assertThat(result.type()).isEqualTo(VoucherType.CASH_PAYMENT);
        assertThat(result.lines()).hasSize(2);
    }

    @Test
    void cashPaymentRequiresCashBankAccount() {
        assertThatThrownBy(() -> service.validate("CASH_PAYMENT",
                request("CASH_PAYMENT", null, List.of(line(EXPENSE, "100", null), line(CASH, null, "100")))))
                .isInstanceOf(VoucherExceptions.InvalidVoucher.class)
                .hasMessageContaining("cashBankAccountId is required");
    }

    @Test
    void cashPaymentRejectsMissingCashCreditLine() {
        assertThatThrownBy(() -> service.validate("CASH_PAYMENT",
                request("CASH_PAYMENT", CASH, List.of(line(EXPENSE, "100", null), line(INCOME, null, "100")))))
                .isInstanceOf(VoucherExceptions.InvalidVoucher.class)
                .hasMessageContaining("must be debits on other accounts");
    }

    @Test
    void cashPaymentRejectsDebitOnCashAccount() {
        assertThatThrownBy(() -> service.validate("CASH_PAYMENT",
                request("CASH_PAYMENT", CASH, List.of(line(EXPENSE, "100", null), line(CASH, "100", null)))))
                .isInstanceOf(VoucherExceptions.InvalidVoucher.class)
                .hasMessageContaining("must credit the cash/bank account");
    }

    @Test
    void cashPaymentRejectsCreditOnNonCashLine() {
        assertThatThrownBy(() -> service.validate("CASH_PAYMENT",
                request("CASH_PAYMENT", CASH,
                        List.of(line(EXPENSE, "200", null), line(CASH, null, "100"), line(INCOME, null, "100")))))
                .isInstanceOf(VoucherExceptions.InvalidVoucher.class)
                .hasMessageContaining("must be debits on other accounts");
    }

    @Test
    void cashPaymentRejectsTwoLinesOnCashAccount() {
        assertThatThrownBy(() -> service.validate("CASH_PAYMENT",
                request("CASH_PAYMENT", CASH,
                        List.of(line(EXPENSE, "100", null), line(CASH, null, "60"), line(CASH, null, "40")))))
                .isInstanceOf(VoucherExceptions.InvalidVoucher.class)
                .hasMessageContaining("found 2");
    }

    // --- Bank payment (same shape as cash payment) -------------------------------

    @Test
    void bankPaymentWithChequeNumberIsValid() {
        VoucherValidationService.ValidatedVoucher result = service.validate("BANK_PAYMENT",
                new VoucherDto.CreateVoucherRequest("BANK_PAYMENT", LocalDate.of(2026, 9, 6), null,
                        BANK, null, "CH-99", null, false, null, null,
                        List.of(line(EXPENSE, "250", null), line(BANK, null, "250"))));

        assertThat(result.type()).isEqualTo(VoucherType.BANK_PAYMENT);
    }

    @Test
    void bankPaymentRejectsCreditOnNonBankLine() {
        assertThatThrownBy(() -> service.validate("BANK_PAYMENT",
                request("BANK_PAYMENT", BANK, List.of(line(BANK, null, "50"), line(INCOME, null, "50")))))
                .isInstanceOf(VoucherExceptions.InvalidVoucher.class)
                .hasMessageContaining("must be debits on other accounts");
    }

    // --- Receipts (mirror) --------------------------------------------------------

    @Test
    void cashReceiptWithSingleDebitOnCashAccountIsValid() {
        VoucherValidationService.ValidatedVoucher result = service.validate("CASH_RECEIPT",
                request("CASH_RECEIPT", CASH, List.of(line(CASH, "75", null), line(INCOME, null, "75"))));

        assertThat(result.type()).isEqualTo(VoucherType.CASH_RECEIPT);
    }

    @Test
    void cashReceiptRejectsCreditOnCashAccount() {
        assertThatThrownBy(() -> service.validate("CASH_RECEIPT",
                request("CASH_RECEIPT", CASH, List.of(line(CASH, null, "75"), line(INCOME, null, "75")))))
                .isInstanceOf(VoucherExceptions.InvalidVoucher.class)
                .hasMessageContaining("must debit the cash/bank account");
    }

    @Test
    void cashReceiptRequiresCashBankAccount() {
        assertThatThrownBy(() -> service.validate("CASH_RECEIPT",
                request("CASH_RECEIPT", null, List.of(line(CASH, "75", null), line(INCOME, null, "75")))))
                .isInstanceOf(VoucherExceptions.InvalidVoucher.class)
                .hasMessageContaining("cashBankAccountId is required");
    }

    @Test
    void bankReceiptRejectsDebitOnNonBankLine() {
        assertThatThrownBy(() -> service.validate("BANK_RECEIPT",
                request("BANK_RECEIPT", BANK, List.of(line(BANK, "50", null), line(EXPENSE, "50", null)))))
                .isInstanceOf(VoucherExceptions.InvalidVoucher.class)
                .hasMessageContaining("must be credits on other accounts");
    }

    // --- Contra -----------------------------------------------------------------

    @Test
    void contraWithDebitAndCreditOnCashAccountFamilyIsValid() {
        VoucherValidationService.ValidatedVoucher result = service.validate("CONTRA",
                request("CONTRA", CASH, List.of(line(BANK, "300", null), line(CASH, null, "300"))));

        assertThat(result.type()).isEqualTo(VoucherType.CONTRA);
    }

    @Test
    void contraRequiresBothSides() {
        assertThatThrownBy(() -> service.validate("CONTRA",
                request("CONTRA", CASH, List.of(line(CASH, "300", null), line(EXPENSE, "300", null)))))
                .isInstanceOf(VoucherExceptions.InvalidVoucher.class)
                .hasMessageContaining("at least one debit line and one credit line");
    }

    @Test
    void contraRequiresCashAccountInExactlyOneLine() {
        assertThatThrownBy(() -> service.validate("CONTRA",
                request("CONTRA", CASH, List.of(line(BANK, "100", null), line(INCOME, null, "100")))))
                .isInstanceOf(VoucherExceptions.InvalidVoucher.class)
                .hasMessageContaining("exactly one line (found 0)");
    }

    @Test
    void contraRejectsTwoLinesOnCashAccount() {
        assertThatThrownBy(() -> service.validate("CONTRA",
                request("CONTRA", CASH,
                        List.of(line(CASH, "50", null), line(CASH, null, "50"), line(BANK, null, "50")))))
                .isInstanceOf(VoucherExceptions.InvalidVoucher.class)
                .hasMessageContaining("found 2");
    }
}
