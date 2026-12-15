package com.none.erp.accounting.voucher.infrastructure.persistence.jooq;

import com.none.erp.accounting.voucher.domain.model.Voucher;
import com.none.erp.accounting.voucher.domain.model.VoucherLine;
import com.none.erp.accounting.voucher.domain.model.VoucherPrintData;
import com.none.erp.accounting.voucher.domain.repository.VoucherRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Condition;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.noCondition;
import static org.jooq.impl.DSL.table;

/**
 * Untyped-jOOQ implementation of the voucher port. Every read filters by
 * organization_id (super-admin cross-tenant access flows through
 * {@link JooqConditions#organizationScope}); the number allocation follows the
 * sale_sequences upsert pattern (row lock via ON CONFLICT DO UPDATE) and the void
 * transition bumps {@code version} inside the UPDATE statement.
 */
@Repository
public class JooqVoucherRepository implements VoucherRepository {

    private final DSLContext dsl;

    public JooqVoucherRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public long nextVoucherNumber(Long organizationId, String voucherType) {
        Record result = dsl.insertInto(table("voucher_sequences"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("voucher_type", String.class), voucherType)
                .set(field("last_number", Long.class), 1L)
                .onConflict(field("organization_id", Long.class), field("voucher_type", String.class))
                .doUpdate()
                // Table-qualified reference: an unqualified "last_number" is ambiguous in the
                // ON CONFLICT DO UPDATE SET projection on Postgres 16 (excluded row vs target row).
                .set(field("last_number", Long.class),
                        field("voucher_sequences.last_number", Long.class).add(1L))
                .returning(field("last_number", Long.class))
                .fetchOne();
        if (result == null || result.get(field("last_number", Long.class)) == null) {
            throw new IllegalStateException("Unable to allocate voucher number");
        }
        return result.get(field("last_number", Long.class));
    }

    @Override
    public Voucher insertVoucher(Voucher voucher) {
        Record inserted = dsl.insertInto(table("vouchers"))
                .set(field("organization_id"), voucher.getOrganizationId())
                .set(field("voucher_type"), voucher.getVoucherType())
                .set(field("voucher_no"), voucher.getVoucherNo())
                .set(field("voucher_date"), voucher.getVoucherDate())
                .set(field("reference_date"), voucher.getReferenceDate())
                .set(field("cash_bank_account_id"), voucher.getCashBankAccountId())
                .set(field("cost_center_id"), voucher.getCostCenterId())
                .set(field("cheque_number"), voucher.getChequeNumber())
                .set(field("narration"), voucher.getNarration())
                .set(field("bill_wise"), voucher.isBillWise())
                .set(field("total_amount"), voucher.getTotalAmount())
                .set(field("status"), voucher.getStatus())
                .set(field("version"), voucher.getVersion())
                .set(field("created_at"), voucher.getCreatedAt())
                .set(field("updated_at"), voucher.getUpdatedAt())
                .set(field("created_by"), voucher.getCreatedBy())
                .set(field("updated_by"), voucher.getUpdatedBy())
                // Explicit id returning: a no-arg returning() expands to table.fields(),
                // which is empty for a plain (untyped) table (see JooqAccountRepository).
                .returning(field("id", Long.class)).fetchOne();
        if (inserted == null) {
            throw new IllegalStateException("Voucher insert returned no row");
        }
        voucher.setId(inserted.get(field("id", Long.class)));
        return voucher;
    }

    @Override
    public void insertVoucherLines(Long voucherId, List<VoucherLine> lines) {
        for (VoucherLine line : lines) {
            Record inserted = dsl.insertInto(table("voucher_lines"))
                    .set(field("voucher_id"), voucherId)
                    .set(field("line_no"), line.getLineNo())
                    .set(field("account_id"), line.getAccountId())
                    .set(field("debit"), line.getDebit())
                    .set(field("credit"), line.getCredit())
                    .set(field("party_id"), line.getPartyId())
                    .set(field("bill_no"), line.getBillNo())
                    .set(field("bill_date"), line.getBillDate())
                    .set(field("cost_center_id"), line.getCostCenterId())
                    .set(field("narration"), line.getNarration())
                    .returning(field("id", Long.class)).fetchOne();
            if (inserted == null) {
                throw new IllegalStateException("Voucher line insert returned no row");
            }
            line.setId(inserted.get(field("id", Long.class)));
        }
    }

    @Override
    public void updateJournalEntryId(Long voucherId, Long organizationId, Long journalEntryId) {
        dsl.update(table("vouchers"))
                .set(field("journal_entry_id"), journalEntryId)
                .where(field("id", Long.class).eq(voucherId))
                .and(field("organization_id", Long.class).eq(organizationId))
                .execute();
    }

    @Override
    public Optional<Voucher> findVoucher(Long id, Long organizationId) {
        Record row = dsl.select().from(table("vouchers"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne();
        return Optional.ofNullable(row).map(this::mapVoucher);
    }

    @Override
    public List<VoucherLine> findVoucherLines(Long voucherId) {
        return dsl.select().from(table("voucher_lines"))
                .where(field("voucher_id", Long.class).eq(voucherId))
                .orderBy(field("line_no", Integer.class).asc())
                .fetch().map(this::mapVoucherLine);
    }

    @Override
    public long countVouchers(Long organizationId, String voucherType,
                              LocalDate fromDate, LocalDate toDate) {
        Long count = dsl.selectCount().from(table("vouchers"))
                .where(filter(organizationId, voucherType, fromDate, toDate))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public List<Voucher> listVouchers(Long organizationId, String voucherType,
                                      LocalDate fromDate, LocalDate toDate, int limit, int offset) {
        return dsl.select().from(table("vouchers"))
                .where(filter(organizationId, voucherType, fromDate, toDate))
                .orderBy(field("voucher_date", LocalDate.class).desc(),
                        field("id", Long.class).desc())
                .limit(limit).offset(offset)
                .fetch().map(this::mapVoucher);
    }

    @Override
    public boolean markVoid(Long id, Long organizationId, Long expectedVersion,
                            Long userId, OffsetDateTime now) {
        Condition versionGuard = expectedVersion == null
                ? noCondition()
                : field("version", Long.class).eq(expectedVersion);
        return dsl.update(table("vouchers"))
                .set(field("status"), "VOID")
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_at"), now)
                .set(field("updated_by"), userId)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("status", String.class).eq("POSTED"))
                .and(versionGuard)
                .execute() == 1;
    }

    @Override
    public Optional<VoucherPrintData> loadPrintData(Long id, Long organizationId) {
        Record row = dsl.select(
                        field("v.id", Long.class).as("id"),
                        field("v.voucher_no", String.class).as("voucher_no"),
                        field("v.voucher_type", String.class).as("voucher_type"),
                        field("v.voucher_date", LocalDate.class).as("voucher_date"),
                        field("v.reference_date", LocalDate.class).as("reference_date"),
                        field("v.narration", String.class).as("narration"),
                        field("v.cheque_number", String.class).as("cheque_number"),
                        field("v.bill_wise", Boolean.class).as("bill_wise"),
                        field("v.total_amount", BigDecimal.class).as("total_amount"),
                        field("v.status", String.class).as("status"),
                        field("v.cash_bank_account_id", Long.class).as("cash_bank_account_id"),
                        field("o.name", String.class).as("org_name"),
                        field("o.code", String.class).as("org_code"),
                        field("a.name", String.class).as("cash_bank_account_name"))
                .from(table("vouchers").as("v"))
                .join(table("organizations").as("o"))
                .on(field("v.organization_id", Long.class).eq(field("o.id", Long.class)))
                .leftJoin(table("accounts").as("a"))
                .on(field("v.cash_bank_account_id", Long.class).eq(field("a.id", Long.class)))
                .where(field("v.id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(
                        field("v.organization_id", Long.class), organizationId))
                .fetchOne();
        if (row == null) {
            return Optional.empty();
        }
        List<VoucherPrintData.VoucherLinePrintRow> lines = dsl.select(
                        field("vl.line_no", Integer.class).as("line_no"),
                        field("vl.account_id", Long.class).as("account_id"),
                        field("acc.code", String.class).as("account_code"),
                        field("acc.name", String.class).as("account_name"),
                        field("vl.debit", BigDecimal.class).as("debit"),
                        field("vl.credit", BigDecimal.class).as("credit"),
                        field("vl.party_id", Long.class).as("party_id"),
                        field("vl.bill_no", String.class).as("bill_no"),
                        field("vl.bill_date", LocalDate.class).as("bill_date"),
                        field("vl.cost_center_id", Long.class).as("cost_center_id"),
                        field("vl.narration", String.class).as("narration"))
                .from(table("voucher_lines").as("vl"))
                .join(table("accounts").as("acc"))
                .on(field("vl.account_id", Long.class).eq(field("acc.id", Long.class)))
                .where(field("vl.voucher_id", Long.class).eq(row.get("id", Long.class)))
                .orderBy(field("vl.line_no", Integer.class).asc())
                .fetch(r -> new VoucherPrintData.VoucherLinePrintRow(
                        r.get("line_no", Integer.class),
                        r.get("account_id", Long.class),
                        r.get("account_code", String.class),
                        r.get("account_name", String.class),
                        r.get("debit", BigDecimal.class),
                        r.get("credit", BigDecimal.class),
                        r.get("party_id", Long.class),
                        r.get("bill_no", String.class),
                        r.get("bill_date", LocalDate.class),
                        r.get("cost_center_id", Long.class),
                        r.get("narration", String.class)));
        return Optional.of(new VoucherPrintData(
                row.get("id", Long.class),
                row.get("voucher_no", String.class),
                row.get("voucher_type", String.class),
                row.get("voucher_date", LocalDate.class),
                row.get("reference_date", LocalDate.class),
                row.get("narration", String.class),
                row.get("cheque_number", String.class),
                Boolean.TRUE.equals(row.get("bill_wise", Boolean.class)),
                row.get("total_amount", BigDecimal.class),
                row.get("status", String.class),
                row.get("org_name", String.class),
                row.get("org_code", String.class),
                row.get("cash_bank_account_id", Long.class),
                row.get("cash_bank_account_name", String.class),
                lines));
    }

    // --- Helpers --------------------------------------------------------------

    private org.jooq.Condition filter(Long organizationId, String voucherType,
                                      LocalDate fromDate, LocalDate toDate) {
        List<Condition> conditions = new ArrayList<>();
        conditions.add(JooqConditions.organizationScope(
                field("organization_id", Long.class), organizationId));
        if (voucherType != null && !voucherType.isBlank()) {
            conditions.add(field("voucher_type", String.class).eq(voucherType));
        }
        if (fromDate != null) {
            conditions.add(field("voucher_date", LocalDate.class).ge(fromDate));
        }
        if (toDate != null) {
            conditions.add(field("voucher_date", LocalDate.class).le(toDate));
        }
        return conditions.stream().reduce(noCondition(), Condition::and);
    }

    private Voucher mapVoucher(Record row) {
        Voucher voucher = new Voucher();
        voucher.setId(row.get("id", Long.class));
        voucher.setOrganizationId(row.get("organization_id", Long.class));
        voucher.setVoucherType(row.get("voucher_type", String.class));
        voucher.setVoucherNo(row.get("voucher_no", String.class));
        voucher.setVoucherDate(row.get("voucher_date", LocalDate.class));
        voucher.setReferenceDate(row.get("reference_date", LocalDate.class));
        voucher.setCashBankAccountId(row.get("cash_bank_account_id", Long.class));
        voucher.setCostCenterId(row.get("cost_center_id", Long.class));
        voucher.setChequeNumber(row.get("cheque_number", String.class));
        voucher.setNarration(row.get("narration", String.class));
        voucher.setBillWise(Boolean.TRUE.equals(row.get("bill_wise", Boolean.class)));
        voucher.setTotalAmount(row.get("total_amount", BigDecimal.class));
        voucher.setStatus(row.get("status", String.class));
        voucher.setJournalEntryId(row.get("journal_entry_id", Long.class));
        voucher.setVersion(row.get("version", Long.class));
        voucher.setCreatedBy(row.get("created_by", Long.class));
        voucher.setUpdatedBy(row.get("updated_by", Long.class));
        voucher.setCreatedAt(row.get("created_at", OffsetDateTime.class));
        voucher.setUpdatedAt(row.get("updated_at", OffsetDateTime.class));
        return voucher;
    }

    private VoucherLine mapVoucherLine(Record row) {
        VoucherLine line = new VoucherLine();
        line.setId(row.get("id", Long.class));
        line.setVoucherId(row.get("voucher_id", Long.class));
        line.setLineNo(row.get("line_no", Integer.class));
        line.setAccountId(row.get("account_id", Long.class));
        line.setDebit(row.get("debit", BigDecimal.class));
        line.setCredit(row.get("credit", BigDecimal.class));
        line.setPartyId(row.get("party_id", Long.class));
        line.setBillNo(row.get("bill_no", String.class));
        line.setBillDate(row.get("bill_date", LocalDate.class));
        line.setCostCenterId(row.get("cost_center_id", Long.class));
        line.setNarration(row.get("narration", String.class));
        return line;
    }
}
