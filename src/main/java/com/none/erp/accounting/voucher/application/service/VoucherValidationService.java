package com.none.erp.accounting.voucher.application.service;

import com.none.erp.accounting.voucher.application.dto.VoucherDto;
import com.none.erp.accounting.voucher.domain.exception.VoucherExceptions;
import com.none.erp.accounting.voucher.domain.model.VoucherType;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Enforces the per-voucher-type line-shape rules on top of the generic balance
 * checks performed by {@code JournalPostingEngine} (which also validates that every
 * account is active and organization-owned).
 *
 * <p><b>Cash/bank kind limitation:</b> the chart of accounts carries no CASH/BANK
 * distinction in {@code accounts.account_type} (V1/V525 seed the ASSET / LIABILITY /
 * EQUITY / INCOME / EXPENSE scheme; the seeded 'Cash' and 'Bank' accounts are both
 * ASSET). The API therefore cannot verify that the account chosen for
 * {@code cashBankAccountId} is actually a cash or bank ledger; it validates that the
 * account exists, is organization-owned and active (delegated to the posting engine)
 * and enforces the single-line shapes below.</p>
 *
 * <ul>
 *   <li>CASH_PAYMENT / BANK_PAYMENT: {@code cashBankAccountId} required; exactly one
 *       line credits it; every other line debits a different account.</li>
 *   <li>CASH_RECEIPT / BANK_RECEIPT: mirror — exactly one line debits it, all other
 *       lines credit other accounts.</li>
 *   <li>CONTRA: {@code cashBankAccountId} required and referenced by exactly one
 *       line; at least one debit and one credit line. For the excess/shortage
 *       passthrough ({@code excessShortageAccountId} + {@code excessShortageAmount})
 *       one extra debit line is appended on the given account; the caller balances
 *       the remaining lines manually (the engine rejects unbalanced entries).</li>
 *   <li>JOURNAL / MULTI_JOURNAL / DEBIT_NOTE / CREDIT_NOTE / OPENING_BALANCE: free
 *       balanced multi-ledger lines; {@code cashBankAccountId} optional.</li>
 * </ul>
 */
@Service
public class VoucherValidationService {

    /** Result of validation: the type plus the effective (passthrough-augmented) line list. */
    public record ValidatedVoucher(VoucherType type, List<VoucherDto.VoucherLineRequest> lines) { }

    public ValidatedVoucher validate(String rawType, VoucherDto.CreateVoucherRequest request) {
        VoucherType type = VoucherType.parse(rawType);

        if (request.chequeNumber() != null && !request.chequeNumber().isBlank() && !type.bankType()) {
            throw new VoucherExceptions.InvalidVoucher(
                    "Cheque number is only accepted for BANK_PAYMENT and BANK_RECEIPT vouchers");
        }
        if ((request.excessShortageAccountId() != null || hasAmount(request.excessShortageAmount()))
                && type != VoucherType.CONTRA) {
            throw new VoucherExceptions.InvalidVoucher(
                    "Excess/shortage passthrough is only accepted for CONTRA vouchers");
        }

        List<VoucherDto.VoucherLineRequest> lines = new ArrayList<>(request.lines());
        if (type == VoucherType.CONTRA && request.excessShortageAccountId() != null
                && hasAmount(request.excessShortageAmount())) {
            lines.add(new VoucherDto.VoucherLineRequest(request.excessShortageAccountId(),
                    money(request.excessShortageAmount()), null, null, null, null, null,
                    "Excess/shortage adjustment"));
        }

        switch (type) {
            case CASH_PAYMENT, BANK_PAYMENT -> validatePayment(type, request, lines);
            case CASH_RECEIPT, BANK_RECEIPT -> validateReceipt(type, request, lines);
            case CONTRA -> validateContra(request, lines);
            case JOURNAL, MULTI_JOURNAL, DEBIT_NOTE, CREDIT_NOTE, OPENING_BALANCE -> {
                // Free balanced multi-ledger lines; balance + account checks run in the engine.
            }
        }
        return new ValidatedVoucher(type, List.copyOf(lines));
    }

    /** Exactly one line credits the cash/bank account; all other lines debit other accounts. */
    private void validatePayment(VoucherType type, VoucherDto.CreateVoucherRequest request,
                                 List<VoucherDto.VoucherLineRequest> lines) {
        requireCashBankAccount(request);
        int cashLines = 0;
        for (VoucherDto.VoucherLineRequest line : lines) {
            boolean onCashAccount = request.cashBankAccountId().equals(line.accountId());
            if (onCashAccount) {
                cashLines++;
                if (debit(line).signum() > 0 || credit(line).signum() <= 0) {
                    throw new VoucherExceptions.InvalidVoucher(
                            type + " must credit the cash/bank account exactly once, not debit it");
                }
            } else if (credit(line).signum() > 0 || debit(line).signum() <= 0) {
                throw new VoucherExceptions.InvalidVoucher(
                        type + " lines other than the cash/bank credit must be debits on other accounts");
            }
        }
        if (cashLines != 1) {
            throw new VoucherExceptions.InvalidVoucher(
                    type + " must reference the cash/bank account in exactly one credit line (found " + cashLines + ")");
        }
    }

    /** Mirror of {@link #validatePayment}: exactly one line debits the cash/bank account. */
    private void validateReceipt(VoucherType type, VoucherDto.CreateVoucherRequest request,
                                 List<VoucherDto.VoucherLineRequest> lines) {
        requireCashBankAccount(request);
        int cashLines = 0;
        for (VoucherDto.VoucherLineRequest line : lines) {
            boolean onCashAccount = request.cashBankAccountId().equals(line.accountId());
            if (onCashAccount) {
                cashLines++;
                if (credit(line).signum() > 0 || debit(line).signum() <= 0) {
                    throw new VoucherExceptions.InvalidVoucher(
                            type + " must debit the cash/bank account exactly once, not credit it");
                }
            } else if (debit(line).signum() > 0 || credit(line).signum() <= 0) {
                throw new VoucherExceptions.InvalidVoucher(
                        type + " lines other than the cash/bank debit must be credits on other accounts");
            }
        }
        if (cashLines != 1) {
            throw new VoucherExceptions.InvalidVoucher(
                    type + " must reference the cash/bank account in exactly one debit line (found " + cashLines + ")");
        }
    }

    /**
     * At least one debit and one credit line, with the cash/bank account appearing in
     * exactly one line (see the class Javadoc for the cash/bank-kind limitation).
     */
    private void validateContra(VoucherDto.CreateVoucherRequest request,
                                List<VoucherDto.VoucherLineRequest> lines) {
        requireCashBankAccount(request);
        int debitLines = 0;
        int creditLines = 0;
        int cashLines = 0;
        for (VoucherDto.VoucherLineRequest line : lines) {
            if (request.cashBankAccountId().equals(line.accountId())) {
                cashLines++;
            }
            if (debit(line).signum() > 0) {
                debitLines++;
            } else if (credit(line).signum() > 0) {
                creditLines++;
            }
        }
        if (debitLines == 0 || creditLines == 0) {
            throw new VoucherExceptions.InvalidVoucher(
                    "CONTRA requires at least one debit line and one credit line");
        }
        if (cashLines != 1) {
            throw new VoucherExceptions.InvalidVoucher(
                    "CONTRA must reference the cash/bank account in exactly one line (found " + cashLines + ")");
        }
    }

    private void requireCashBankAccount(VoucherDto.CreateVoucherRequest request) {
        if (request.cashBankAccountId() == null) {
            throw new VoucherExceptions.InvalidVoucher(
                    "cashBankAccountId is required for this voucher type");
        }
    }

    private static boolean hasAmount(BigDecimal value) {
        return value != null && value.signum() != 0;
    }

    private static BigDecimal debit(VoucherDto.VoucherLineRequest line) {
        return money(line.debit());
    }

    private static BigDecimal credit(VoucherDto.VoucherLineRequest line) {
        return money(line.credit());
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }
}
