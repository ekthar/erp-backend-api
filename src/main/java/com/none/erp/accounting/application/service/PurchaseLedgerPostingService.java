package com.none.erp.accounting.application.service;

import com.none.erp.accounting.domain.enums.JournalEntryStatus;
import com.none.erp.accounting.domain.repository.PurchasePostingRepository;
import com.none.erp.accounting.domain.repository.PurchasePostingRepository.PurchaseJournalHeader;
import com.none.erp.accounting.domain.repository.PurchasePostingRepository.PurchaseLedgerMapping;
import com.none.erp.accounting.domain.repository.PurchasePostingRepository.SubLedgerMovement;
import com.none.erp.accounting.contract.AccountingPostingContract;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Accounting-owned implementation of {@link AccountingPostingContract}. Posts purchase invoices
 * and purchase-return reversals into the journal/accounts-payable ledgers.
 *
 * <p>The {@code purchase_ledger_mappings} lookup is a purchasing-owned configuration table, but it
 * drives accounting account resolution; the read stays here (documented in the boundary allowlist)
 * so the posting behaviour is identical to the prior purchasing-side implementation.
 */
@Service
public class PurchaseLedgerPostingService implements AccountingPostingContract {

    private final PurchasePostingRepository repository;

    public PurchaseLedgerPostingService(PurchasePostingRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void postPurchaseInvoice(PurchaseInvoicePosting posting) {
        Long organizationId = posting.organizationId();
        Long supplierId = posting.supplierId();
        Long invoiceId = posting.invoiceId();
        BigDecimal cess = posting.cess();
        BigDecimal payable = posting.total().setScale(2, RoundingMode.HALF_UP);
        BigDecimal debits = posting.subtotal().add(posting.cgst()).add(posting.sgst())
                .add(posting.igst()).add(cess).setScale(2, RoundingMode.HALF_UP);
        if (debits.compareTo(payable) != 0) {
            throw new IllegalArgumentException("Purchase invoice tax components do not reconcile with the payable total");
        }

        PurchaseLedgerMapping mapping = ledgerMapping(organizationId);
        Long inventoryAccount = validateMappedAccount(mapping.inventoryAccountId(), organizationId, "Inventory");
        Long cgstAccount = validateMappedAccount(mapping.inputCgstAccountId(), organizationId, "Input CGST");
        Long sgstAccount = validateMappedAccount(mapping.inputSgstAccountId(), organizationId, "Input SGST");
        Long igstAccount = validateMappedAccount(mapping.inputIgstAccountId(), organizationId, "Input IGST");
        Long payableAccount = validateMappedAccount(mapping.payableAccountId(), organizationId, "Supplier payable");
        Long cessAccount = cess.signum() > 0
                ? validateMappedAccount(mapping.inputCessAccountId(), organizationId, "Input cess")
                : nullableMappedAccount(mapping.inputCessAccountId(), organizationId, "Input cess");

        Long entryId = repository.insertJournalEntry(new PurchaseJournalHeader(
                organizationId, posting.storeId(),
                "PURCHASE-" + invoiceId + "-" + UUID.randomUUID(),
                posting.invoiceDate(), "PURCHASE_INVOICE", invoiceId,
                "Purchase invoice " + invoiceId, JournalEntryStatus.POSTED.code(), OffsetDateTime.now()));

        insertLine(entryId, inventoryAccount, posting.subtotal(), BigDecimal.ZERO, invoiceId, null);
        insertLine(entryId, cgstAccount, posting.cgst(), BigDecimal.ZERO, invoiceId, null);
        insertLine(entryId, sgstAccount, posting.sgst(), BigDecimal.ZERO, invoiceId, null);
        insertLine(entryId, igstAccount, posting.igst(), BigDecimal.ZERO, invoiceId, null);
        insertLine(entryId, cessAccount, cess, BigDecimal.ZERO, invoiceId, null);
        Long payableLine = insertLine(entryId, payableAccount, BigDecimal.ZERO, payable, invoiceId, supplierId);

        repository.insertPayable(new SubLedgerMovement(organizationId, supplierId, payableLine, "PURCHASE_INVOICE", invoiceId,
                BigDecimal.ZERO, payable, payable, posting.invoiceDate()));
    }

    @Override
    @Transactional
    public void postPurchaseReturnReversal(PurchaseReturnPosting posting) {
        Long organizationId = posting.organizationId();
        Long supplierId = posting.supplierId();
        Long returnId = posting.returnId();
        BigDecimal cess = posting.cess();

        BigDecimal inventoryValue = posting.subtotal().setScale(2, RoundingMode.HALF_UP);
        BigDecimal payableValue = posting.total().setScale(2, RoundingMode.HALF_UP);
        BigDecimal debits = payableValue;
        BigDecimal credits = inventoryValue.add(posting.cgst()).add(posting.sgst())
                .add(posting.igst()).add(cess).setScale(2, RoundingMode.HALF_UP);
        if (payableValue.signum() <= 0 || debits.compareTo(credits) != 0) {
            throw new IllegalArgumentException("Purchase return amounts do not reconcile");
        }

        PurchaseLedgerMapping mapping = ledgerMapping(organizationId);
        Long inventoryAccount = validateMappedAccount(mapping.inventoryAccountId(), organizationId, "Inventory");
        Long cgstAccount = validateMappedAccount(mapping.inputCgstAccountId(), organizationId, "Input CGST");
        Long sgstAccount = validateMappedAccount(mapping.inputSgstAccountId(), organizationId, "Input SGST");
        Long igstAccount = validateMappedAccount(mapping.inputIgstAccountId(), organizationId, "Input IGST");
        Long payableAccount = validateMappedAccount(mapping.payableAccountId(), organizationId, "Supplier payable");
        Long cessAccount = cess.signum() > 0
                ? validateMappedAccount(mapping.inputCessAccountId(), organizationId, "Input cess")
                : nullableMappedAccount(mapping.inputCessAccountId(), organizationId, "Input cess");

        Long entryId = repository.insertJournalEntry(new PurchaseJournalHeader(
                organizationId, posting.storeId(),
                "PURCHASE-RETURN-" + returnId + "-" + UUID.randomUUID(),
                posting.returnDate(), "PURCHASE_RETURN", returnId,
                "Purchase return " + returnId, JournalEntryStatus.POSTED.code(), OffsetDateTime.now()));

        Long payableLine = insertLine(entryId, payableAccount, payableValue, BigDecimal.ZERO, returnId, supplierId);
        insertLine(entryId, inventoryAccount, BigDecimal.ZERO, inventoryValue, returnId, null);
        insertLine(entryId, cgstAccount, BigDecimal.ZERO, posting.cgst(), returnId, null);
        insertLine(entryId, sgstAccount, BigDecimal.ZERO, posting.sgst(), returnId, null);
        insertLine(entryId, igstAccount, BigDecimal.ZERO, posting.igst(), returnId, null);
        insertLine(entryId, cessAccount, BigDecimal.ZERO, cess, returnId, null);

        repository.insertPayable(new SubLedgerMovement(organizationId, supplierId, payableLine, "PURCHASE_RETURN", returnId,
                payableValue, BigDecimal.ZERO, payableValue.negate(), posting.returnDate()));
    }

    private PurchaseLedgerMapping ledgerMapping(Long organizationId) {
        return repository.findLedgerMapping(organizationId)
                .orElseThrow(() -> new IllegalStateException(
                        "Purchase ledger mapping is not configured for organization " + organizationId));
    }

    private Long validateMappedAccount(Long accountId, Long organizationId, String label) {
        if (accountId == null) {
            throw new IllegalStateException(label + " account mapping is missing for organization " + organizationId);
        }
        if (!accountIsActiveForOrganization(accountId, organizationId)) {
            throw new IllegalStateException(label + " account mapping is not an active account in organization " + organizationId);
        }
        return accountId;
    }

    private Long nullableMappedAccount(Long accountId, Long organizationId, String label) {
        if (accountId != null && !accountIsActiveForOrganization(accountId, organizationId)) {
            throw new IllegalStateException(label + " account mapping is not an active account in organization " + organizationId);
        }
        return accountId;
    }

    private boolean accountIsActiveForOrganization(Long accountId, Long organizationId) {
        return repository.accountIsActive(accountId, organizationId);
    }

    private Long insertLine(Long entryId, Long accountId, BigDecimal debit, BigDecimal credit,
                            Long invoiceId, Long partyId) {
        if (debit.signum() == 0 && credit.signum() == 0) {
            return null;
        }
        return repository.insertJournalLine(entryId, accountId, debit, credit, partyId,
                "PURCHASE_INVOICE:" + invoiceId);
    }
}
