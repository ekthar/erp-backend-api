package com.none.erp.accounting.voucher.domain.repository;

import com.none.erp.accounting.voucher.domain.model.Voucher;
import com.none.erp.accounting.voucher.domain.model.VoucherLine;
import com.none.erp.accounting.voucher.domain.model.VoucherPrintData;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Port for voucher persistence. Implementations are responsible for tenant scoping
 * (every query filters by organization_id) and the in-SQL optimistic version bump.
 */
public interface VoucherRepository {

    /**
     * Atomically allocates the next counter for (organizationId, voucherType).
     * Must be called inside the create transaction; the row lock taken by the
     * upsert serializes concurrent creators of the same voucher type.
     */
    long nextVoucherNumber(Long organizationId, String voucherType);

    Voucher insertVoucher(Voucher voucher);

    void insertVoucherLines(Long voucherId, List<VoucherLine> lines);

    /** Persists the journal entry created by the posting engine onto the voucher. */
    void updateJournalEntryId(Long voucherId, Long organizationId, Long journalEntryId);

    Optional<Voucher> findVoucher(Long id, Long organizationId);

    List<VoucherLine> findVoucherLines(Long voucherId);

    long countVouchers(Long organizationId, String voucherType, LocalDate fromDate, LocalDate toDate);

    List<Voucher> listVouchers(Long organizationId, String voucherType,
                               LocalDate fromDate, LocalDate toDate, int limit, int offset);

    /**
     * Transitions POSTED -> VOID with an in-SQL version bump. When
     * {@code expectedVersion} is non-null it is also matched in the WHERE clause;
     * a zero-row update signals either a state or a version conflict for the caller
     * to disambiguate.
     */
    boolean markVoid(Long id, Long organizationId, Long expectedVersion, Long userId, java.time.OffsetDateTime now);

    /** Loads the print view: voucher header + organization display data + account names. */
    Optional<VoucherPrintData> loadPrintData(Long id, Long organizationId);
}
