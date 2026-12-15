package com.none.erp.tax.gstr.infrastructure.persistence.jooq;

import com.none.erp.tax.gstr.domain.repository.GstrSourceRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Result;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Untyped jOOQ reads backing the GSTR toolkit. Every query is scoped by organization_id and
 * a date range. Sources (allowlisted cross-module reads):
 * sales, sale_taxes (component split CGST/SGST/IGST), tax_documents + tax_document_lines
 * (buyer GSTIN, place of supply, rate-wise lines), gst_registrations (store state fallback),
 * invoice_number_sequences (document numbering), purchase_invoices + purchase_invoice_lines
 * (input tax columns, V64), suppliers -> parties.tax_number (supplier GSTIN).
 */
@Repository
public class JooqGstrSourceRepository implements GstrSourceRepository {

    private static final String NOT_B2B =
            "NOT EXISTS (SELECT 1 FROM tax_documents td WHERE td.sale_id = s.id"
                    + " AND td.customer_gstin IS NOT NULL) ";

    private final DSLContext dsl;

    public JooqGstrSourceRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public List<OutwardBucket> findOutwardBuckets(Long organizationId, LocalDate from, LocalDate to,
                                                  boolean excludeB2b) {
        String notB2b = excludeB2b ? " AND " + NOT_B2B : "";
        String sql = """
                SELECT s.store_id AS store_id,
                       CASE WHEN st.tax_component = 'IGST' THEN st.rate ELSE st.rate * 2 END AS gst_rate,
                       SUM(st.taxable_amount) AS taxable_amount,
                       SUM(CASE WHEN st.tax_component = 'CGST' THEN st.tax_amount ELSE 0 END) AS cgst,
                       SUM(CASE WHEN st.tax_component = 'SGST' THEN st.tax_amount ELSE 0 END) AS sgst,
                       SUM(CASE WHEN st.tax_component = 'IGST' THEN st.tax_amount ELSE 0 END) AS igst
                FROM sales s
                JOIN sale_taxes st ON st.sale_id = s.id
                WHERE s.organization_id = ? AND s.status = 'COMPLETED'
                  AND s.business_date BETWEEN ? AND ?""" + notB2b + """
                GROUP BY s.store_id, gst_rate
                ORDER BY s.store_id, gst_rate""";
        return fetch(sql, organizationId, from, to).map(this::mapOutwardBucket);
    }

    private OutwardBucket mapOutwardBucket(Record r) {
        return new OutwardBucket(
                r.get("store_id", Long.class),
                orZero(r.get("gst_rate", BigDecimal.class)),
                orZero(r.get("taxable_amount", BigDecimal.class)),
                orZero(r.get("cgst", BigDecimal.class)),
                orZero(r.get("sgst", BigDecimal.class)),
                orZero(r.get("igst", BigDecimal.class)));
    }

    @Override
    public List<B2cLargeRow> findB2cLargeRows(Long organizationId, LocalDate from, LocalDate to,
                                              BigDecimal largeInvoiceThreshold) {
        String sql = """
                SELECT s.store_id AS store_id,
                       s.sale_no AS sale_no,
                       s.grand_total AS invoice_value,
                       CASE WHEN st.tax_component = 'IGST' THEN st.rate ELSE st.rate * 2 END AS gst_rate,
                       SUM(st.taxable_amount) AS taxable_amount,
                       SUM(CASE WHEN st.tax_component = 'CGST' THEN st.tax_amount ELSE 0 END) AS cgst,
                       SUM(CASE WHEN st.tax_component = 'SGST' THEN st.tax_amount ELSE 0 END) AS sgst,
                       SUM(CASE WHEN st.tax_component = 'IGST' THEN st.tax_amount ELSE 0 END) AS igst
                FROM sales s
                JOIN sale_taxes st ON st.sale_id = s.id
                WHERE s.organization_id = ? AND s.status = 'COMPLETED'
                  AND s.business_date BETWEEN ? AND ?
                  AND s.grand_total > ?
                  AND """ + NOT_B2B + """
                  AND EXISTS (SELECT 1 FROM sale_taxes ig WHERE ig.sale_id = s.id
                              AND ig.tax_component = 'IGST' AND ig.tax_amount > 0)
                GROUP BY s.id, s.store_id, s.sale_no, s.grand_total, gst_rate
                ORDER BY s.sale_no""";
        return fetch(sql, organizationId, from, to, largeInvoiceThreshold)
                .map(r -> new B2cLargeRow(
                        r.get("store_id", Long.class),
                        r.get("sale_no", String.class),
                        orZero(r.get("invoice_value", BigDecimal.class)),
                        orZero(r.get("gst_rate", BigDecimal.class)),
                        orZero(r.get("taxable_amount", BigDecimal.class)),
                        orZero(r.get("cgst", BigDecimal.class)),
                        orZero(r.get("sgst", BigDecimal.class)),
                        orZero(r.get("igst", BigDecimal.class))));
    }

    @Override
    public long countSales(Long organizationId, LocalDate from, LocalDate to) {
        Record r = dsl.fetchOne("""
                SELECT COUNT(*) AS cnt FROM sales s
                WHERE s.organization_id = ? AND s.status = 'COMPLETED'
                  AND s.business_date BETWEEN ? AND ?""", organizationId, from, to);
        return r == null ? 0 : r.get("cnt", Long.class);
    }

    @Override
    public long countTaxDocuments(Long organizationId, LocalDate from, LocalDate to) {
        Record r = dsl.fetchOne("""
                SELECT COUNT(*) AS cnt
                FROM tax_documents td
                JOIN sales s ON s.id = td.sale_id
                WHERE td.organization_id = ? AND td.document_type = 'TAX_INVOICE'
                  AND s.business_date BETWEEN ? AND ?""", organizationId, from, to);
        return r == null ? 0 : r.get("cnt", Long.class);
    }

    @Override
    public List<B2bRateRow> findB2bRateRows(Long organizationId, LocalDate from, LocalDate to) {
        String sql = """
                SELECT td.id AS document_id,
                       td.invoice_number AS invoice_number,
                       td.customer_gstin AS buyer_gstin,
                       td.place_of_supply_state AS place_of_supply_state,
                       s.business_date AS invoice_date,
                       (tdl.cgst_rate + tdl.sgst_rate + tdl.igst_rate) AS gst_rate,
                       SUM(tdl.taxable_amount) AS taxable_amount,
                       SUM(tdl.cgst_amount) AS cgst,
                       SUM(tdl.sgst_amount) AS sgst,
                       SUM(tdl.igst_amount) AS igst,
                       SUM(tdl.cess_amount) AS cess
                FROM tax_documents td
                JOIN sales s ON s.id = td.sale_id
                JOIN tax_document_lines tdl ON tdl.tax_document_id = td.id
                WHERE td.organization_id = ? AND td.document_type = 'TAX_INVOICE'
                  AND s.business_date BETWEEN ? AND ?
                GROUP BY td.id, td.invoice_number, td.customer_gstin, td.place_of_supply_state,
                         s.business_date, gst_rate
                ORDER BY td.invoice_number, gst_rate""";
        return fetch(sql, organizationId, from, to)
                .map(r -> new B2bRateRow(
                        r.get("document_id", Long.class),
                        r.get("invoice_number", String.class),
                        r.get("buyer_gstin", String.class),
                        r.get("place_of_supply_state", String.class),
                        r.get("invoice_date", LocalDate.class),
                        orZero(r.get("gst_rate", BigDecimal.class)),
                        orZero(r.get("taxable_amount", BigDecimal.class)),
                        orZero(r.get("cgst", BigDecimal.class)),
                        orZero(r.get("sgst", BigDecimal.class)),
                        orZero(r.get("igst", BigDecimal.class)),
                        orZero(r.get("cess", BigDecimal.class))));
    }

    @Override
    public List<CdnRateRow> findCdnRateRows(Long organizationId, LocalDate from, LocalDate to) {
        String sql = """
                SELECT td.id AS document_id,
                       td.document_type AS document_type,
                       td.invoice_number AS invoice_number,
                       td.customer_gstin AS buyer_gstin,
                       td.place_of_supply_state AS place_of_supply_state,
                       COALESCE(s.business_date, td.created_at::date) AS note_date,
                       (tdl.cgst_rate + tdl.sgst_rate + tdl.igst_rate) AS gst_rate,
                       SUM(tdl.taxable_amount) AS taxable_amount,
                       SUM(tdl.cgst_amount) AS cgst,
                       SUM(tdl.sgst_amount) AS sgst,
                       SUM(tdl.igst_amount) AS igst,
                       SUM(tdl.cess_amount) AS cess
                FROM tax_documents td
                LEFT JOIN sales s ON s.id = td.sale_id
                JOIN tax_document_lines tdl ON tdl.tax_document_id = td.id
                WHERE td.organization_id = ?
                  AND td.document_type IN ('CREDIT_NOTE', 'DEBIT_NOTE')
                  AND COALESCE(s.business_date, td.created_at::date) BETWEEN ? AND ?
                GROUP BY td.id, td.document_type, td.invoice_number, td.customer_gstin,
                         td.place_of_supply_state, note_date, gst_rate
                ORDER BY td.invoice_number, gst_rate""";
        return fetch(sql, organizationId, from, to)
                .map(r -> new CdnRateRow(
                        r.get("document_id", Long.class),
                        r.get("document_type", String.class),
                        r.get("invoice_number", String.class),
                        r.get("buyer_gstin", String.class),
                        r.get("place_of_supply_state", String.class),
                        r.get("note_date", LocalDate.class),
                        orZero(r.get("gst_rate", BigDecimal.class)),
                        orZero(r.get("taxable_amount", BigDecimal.class)),
                        orZero(r.get("cgst", BigDecimal.class)),
                        orZero(r.get("sgst", BigDecimal.class)),
                        orZero(r.get("igst", BigDecimal.class)),
                        orZero(r.get("cess", BigDecimal.class))));
    }

    @Override
    public List<DocumentSeriesRow> findDocumentSeries(Long organizationId, String financialYear) {
        String sql = """
                SELECT store_id, registration_id, financial_year, format_pattern,
                       GREATEST(next_sequence - 1, 0) AS sequences_issued
                FROM invoice_number_sequences
                WHERE organization_id = ? AND financial_year = ?
                ORDER BY store_id, registration_id""";
        return fetch(sql, organizationId, financialYear)
                .map(r -> new DocumentSeriesRow(
                        r.get("store_id", Long.class),
                        r.get("registration_id", Long.class),
                        r.get("financial_year", String.class),
                        r.get("format_pattern", String.class),
                        orZero(r.get("sequences_issued", BigDecimal.class)).longValue()));
    }

    @Override
    public List<StoreStateRow> findStoreStateCodes(Long organizationId) {
        String sql = """
                SELECT store_id, MIN(state_code) AS state_code
                FROM gst_registrations
                WHERE organization_id = ? AND is_active = TRUE
                GROUP BY store_id""";
        return fetch(sql, organizationId)
                .map(r -> new StoreStateRow(
                        r.get("store_id", Long.class),
                        r.get("state_code", String.class)));
    }

    @Override
    public Optional<String> findFilerGstin(Long organizationId) {
        Record r = dsl.fetchOne("""
                        SELECT MIN(gstin) AS gstin
                        FROM gst_registrations
                        WHERE organization_id = ? AND is_active = TRUE""", organizationId);
        return Optional.ofNullable(r == null ? null : r.get("gstin", String.class));
    }

    @Override
    public List<BooksPurchaseRow> findBooksPurchases(Long organizationId, LocalDate from, LocalDate to) {
        String sql = """
                SELECT p.tax_number AS supplier_gstin,
                       pi.invoice_no AS invoice_no,
                       pi.invoice_date AS invoice_date,
                       pi.subtotal AS taxable_value,
                       COALESCE(SUM(pil.igst_amount), 0) AS igst,
                       COALESCE(SUM(pil.cgst_amount), 0) AS cgst,
                       COALESCE(SUM(pil.sgst_amount), 0) AS sgst,
                       COALESCE(SUM(pil.cess_amount), 0) AS cess,
                       pi.grand_total AS invoice_value
                FROM purchase_invoices pi
                JOIN suppliers sup ON sup.party_id = pi.supplier_id
                JOIN parties p ON p.id = sup.party_id
                LEFT JOIN purchase_invoice_lines pil ON pil.purchase_invoice_id = pi.id
                WHERE pi.organization_id = ? AND pi.invoice_date BETWEEN ? AND ?
                GROUP BY p.tax_number, pi.invoice_no, pi.invoice_date, pi.subtotal, pi.grand_total
                ORDER BY pi.invoice_no""";
        return fetch(sql, organizationId, from, to)
                .map(r -> new BooksPurchaseRow(
                        r.get("supplier_gstin", String.class),
                        r.get("invoice_no", String.class),
                        r.get("invoice_date", LocalDate.class),
                        orZero(r.get("taxable_value", BigDecimal.class)),
                        orZero(r.get("igst", BigDecimal.class)),
                        orZero(r.get("cgst", BigDecimal.class)),
                        orZero(r.get("sgst", BigDecimal.class)),
                        orZero(r.get("cess", BigDecimal.class)),
                        orZero(r.get("invoice_value", BigDecimal.class))));
    }

    @Override
    public ItcTotals findItcTotals(Long organizationId, LocalDate from, LocalDate to) {
        Record r = dsl.fetchOne("""
                SELECT COUNT(DISTINCT pi.id) AS invoice_count,
                       COALESCE(SUM(pi.subtotal), 0) AS taxable_value,
                       COALESCE(SUM(pil.igst_amount), 0) AS igst,
                       COALESCE(SUM(pil.cgst_amount), 0) AS cgst,
                       COALESCE(SUM(pil.sgst_amount), 0) AS sgst,
                       COALESCE(SUM(pil.cess_amount), 0) AS cess
                FROM purchase_invoices pi
                LEFT JOIN purchase_invoice_lines pil ON pil.purchase_invoice_id = pi.id
                WHERE pi.organization_id = ? AND pi.invoice_date BETWEEN ? AND ?""",
                organizationId, from, to);
        if (r == null) {
            return new ItcTotals(0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, BigDecimal.ZERO);
        }
        return new ItcTotals(
                orZero(r.get("invoice_count", BigDecimal.class)).longValue(),
                orZero(r.get("taxable_value", BigDecimal.class)),
                orZero(r.get("igst", BigDecimal.class)),
                orZero(r.get("cgst", BigDecimal.class)),
                orZero(r.get("sgst", BigDecimal.class)),
                orZero(r.get("cess", BigDecimal.class)));
    }

    private Result<Record> fetch(String sql, Object... bindings) {
        return dsl.resultQuery(sql, bindings).fetch();
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
