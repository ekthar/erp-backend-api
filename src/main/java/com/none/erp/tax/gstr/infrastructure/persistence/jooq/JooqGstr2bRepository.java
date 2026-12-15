package com.none.erp.tax.gstr.infrastructure.persistence.jooq;

import com.none.erp.tax.gstr.domain.model.Gstr2bImport;
import com.none.erp.tax.gstr.domain.model.Gstr2bInvoice;
import com.none.erp.tax.gstr.domain.model.Gstr2bMatchStatus;
import com.none.erp.tax.gstr.domain.repository.Gstr2bRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Result;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqGstr2bRepository implements Gstr2bRepository {

    private final DSLContext dsl;

    public JooqGstr2bRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Gstr2bImport insertImport(Gstr2bImport gstrImport) {
        Record r = dsl.fetchOne("""
                        INSERT INTO gstr_2b_imports (organization_id, period_month, period_year,
                            imported_by, invoice_count, total_taxable, total_tax, raw_payload, created_by, updated_by)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?)
                        RETURNING id, imported_at""",
                gstrImport.organizationId(),
                gstrImport.periodMonth(),
                gstrImport.periodYear(),
                gstrImport.importedBy(),
                gstrImport.invoiceCount(),
                gstrImport.totalTaxable(),
                gstrImport.totalTax(),
                gstrImport.rawPayload(),
                gstrImport.importedBy(),
                gstrImport.importedBy());
        return new Gstr2bImport(
                r.get("id", Long.class),
                gstrImport.organizationId(),
                gstrImport.periodMonth(),
                gstrImport.periodYear(),
                gstrImport.importedBy(),
                r.get("imported_at", OffsetDateTime.class),
                gstrImport.invoiceCount(),
                gstrImport.totalTaxable(),
                gstrImport.totalTax(),
                gstrImport.rawPayload());
    }

    @Override
    public void insertInvoices(Long importId, List<Gstr2bInvoice> invoices) {
        for (Gstr2bInvoice invoice : invoices) {
            dsl.insertInto(table("gstr_2b_invoices"))
                    .set(field("import_id"), importId)
                    .set(field("gstin"), invoice.gstin())
                    .set(field("invoice_no"), invoice.invoiceNo())
                    .set(field("invoice_date"), invoice.invoiceDate())
                    .set(field("taxable_value"), invoice.taxableValue())
                    .set(field("igst"), invoice.igst())
                    .set(field("cgst"), invoice.cgst())
                    .set(field("sgst"), invoice.sgst())
                    .set(field("cess"), invoice.cess())
                    .set(field("place_of_supply"), invoice.placeOfSupply())
                    .set(field("doc_type"), invoice.docType())
                    .set(field("match_status"), Gstr2bMatchStatus.PENDING.name())
                    .execute();
        }
    }

    @Override
    public void deleteImport(Long importId) {
        dsl.deleteFrom(table("gstr_2b_imports"))
                .where(field("id", Long.class).eq(importId))
                .execute();
    }

    @Override
    public Optional<Gstr2bImport> findImportById(Long organizationId, Long importId) {
        Record r = dsl.fetchOne("""
                        SELECT id, organization_id, period_month, period_year, imported_by, imported_at,
                               invoice_count, total_taxable, total_tax, raw_payload::text AS raw_payload
                        FROM gstr_2b_imports
                        WHERE id = ? AND organization_id = ?""", importId, organizationId);
        return Optional.ofNullable(r).map(this::mapImport);
    }

    @Override
    public Optional<Gstr2bImport> findImportByPeriod(Long organizationId, int periodMonth, int periodYear) {
        Record r = dsl.fetchOne("""
                        SELECT id, organization_id, period_month, period_year, imported_by, imported_at,
                               invoice_count, total_taxable, total_tax, raw_payload::text AS raw_payload
                        FROM gstr_2b_imports
                        WHERE organization_id = ? AND period_month = ? AND period_year = ?""",
                organizationId, periodMonth, periodYear);
        return Optional.ofNullable(r).map(this::mapImport);
    }

    @Override
    public long countReconciledInvoices(Long importId) {
        Record r = dsl.fetchOne("""
                        SELECT COUNT(*) AS cnt FROM gstr_2b_invoices
                        WHERE import_id = ? AND match_status <> 'PENDING'""", importId);
        return r == null ? 0 : r.get("cnt", Long.class);
    }

    @Override
    public List<Gstr2bInvoice> findInvoices(Long importId) {
        return dsl.resultQuery("""
                        SELECT id, import_id, gstin, invoice_no, invoice_date, taxable_value, igst, cgst,
                               sgst, cess, place_of_supply, doc_type, match_status, match_note
                        FROM gstr_2b_invoices
                        WHERE import_id = ?
                        ORDER BY gstin, invoice_no""", importId)
                .fetch()
                .map(this::mapInvoice);
    }

    @Override
    public long countInvoices(Long importId, Gstr2bMatchStatus status) {
        Record r = status == null
                ? dsl.fetchOne("SELECT COUNT(*) AS cnt FROM gstr_2b_invoices WHERE import_id = ?", importId)
                : dsl.fetchOne("""
                        SELECT COUNT(*) AS cnt FROM gstr_2b_invoices
                        WHERE import_id = ? AND match_status = ?""", importId, status.name());
        return r == null ? 0 : r.get("cnt", Long.class);
    }

    @Override
    public BigDecimal sumTaxByStatus(Long importId, List<Gstr2bMatchStatus> statuses) {
        if (statuses.isEmpty()) {
            return BigDecimal.ZERO;
        }
        String placeholders = String.join(", ", statuses.stream().map(s -> "?").toList());
        Object[] bindings = new Object[statuses.size() + 1];
        bindings[0] = importId;
        for (int i = 0; i < statuses.size(); i++) {
            bindings[i + 1] = statuses.get(i).name();
        }
        Record r = dsl.fetchOne("""
                        SELECT COALESCE(SUM(igst + cgst + sgst + cess), 0) AS total_tax
                        FROM gstr_2b_invoices
                        WHERE import_id = ? AND match_status IN (%s)""".formatted(placeholders),
                bindings);
        return r == null ? BigDecimal.ZERO : orZero(r.get("total_tax", BigDecimal.class));
    }

    @Override
    public void updateMatchStatus(Long invoiceId, Gstr2bMatchStatus status, String matchNote) {
        dsl.execute("""
                        UPDATE gstr_2b_invoices
                        SET match_status = ?, match_note = ?, version = version + 1,
                            updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?""", status.name(), matchNote, invoiceId);
    }

    @Override
    public List<Gstr2bInvoice> pageInvoices(Long importId, int page, int size) {
        return dsl.resultQuery("""
                        SELECT id, import_id, gstin, invoice_no, invoice_date, taxable_value, igst, cgst,
                               sgst, cess, place_of_supply, doc_type, match_status, match_note
                        FROM gstr_2b_invoices
                        WHERE import_id = ?
                        ORDER BY gstin, invoice_no
                        LIMIT ? OFFSET ?""", importId, size, (long) page * size)
                .fetch()
                .map(this::mapInvoice);
    }

    private Gstr2bImport mapImport(Record r) {
        return new Gstr2bImport(
                r.get("id", Long.class),
                r.get("organization_id", Long.class),
                r.get("period_month", Integer.class),
                r.get("period_year", Integer.class),
                r.get("imported_by", Long.class),
                r.get("imported_at", OffsetDateTime.class),
                r.get("invoice_count", Integer.class),
                orZero(r.get("total_taxable", BigDecimal.class)),
                orZero(r.get("total_tax", BigDecimal.class)),
                r.get("raw_payload", String.class));
    }

    private Gstr2bInvoice mapInvoice(Record r) {
        return new Gstr2bInvoice(
                r.get("id", Long.class),
                r.get("import_id", Long.class),
                r.get("gstin", String.class),
                r.get("invoice_no", String.class),
                r.get("invoice_date", LocalDate.class),
                orZero(r.get("taxable_value", BigDecimal.class)),
                orZero(r.get("igst", BigDecimal.class)),
                orZero(r.get("cgst", BigDecimal.class)),
                orZero(r.get("sgst", BigDecimal.class)),
                orZero(r.get("cess", BigDecimal.class)),
                r.get("place_of_supply", String.class),
                r.get("doc_type", String.class),
                r.get("match_status", String.class),
                r.get("match_note", String.class));
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
