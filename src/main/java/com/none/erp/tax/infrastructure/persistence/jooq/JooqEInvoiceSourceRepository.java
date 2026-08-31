package com.none.erp.tax.infrastructure.persistence.jooq;

import com.none.erp.tax.domain.repository.EInvoiceSourceRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqEInvoiceSourceRepository implements EInvoiceSourceRepository {

    private final DSLContext dsl;

    public JooqEInvoiceSourceRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<InvoiceHeader> findInvoiceHeader(Long organizationId, Long taxDocumentId) {
        Record header = dsl.select(
                        field("d.business_date", LocalDate.class).as("business_date"),
                        field("d.invoice_number", String.class).as("invoice_number"),
                        field("d.document_type", String.class).as("document_type"),
                        field("d.place_of_supply_state", String.class).as("place_of_supply_state"),
                        field("d.total_taxable_amount", BigDecimal.class).as("total_taxable_amount"),
                        field("d.total_tax_amount", BigDecimal.class).as("total_tax_amount"),
                        field("s.grand_total", BigDecimal.class).as("grand_total"),
                        field("r.gstin", String.class).as("seller_gstin"),
                        field("r.legal_name", String.class).as("seller_legal_name"),
                        field("r.state_code", String.class).as("seller_state_code"),
                        field("o.name", String.class).as("organization_name"),
                        field("st.phone", String.class).as("seller_phone"),
                        field("st.email", String.class).as("seller_email"),
                        field("a.street", String.class).as("seller_street"),
                        field("a.city", String.class).as("seller_city"),
                        field("a.postal_code", String.class).as("seller_postal_code"))
                .from(table("tax_documents").as("d"))
                .join(table("sales").as("s")).on(field("s.id", Long.class).eq(field("d.sale_id", Long.class)))
                .join(table("gst_registrations").as("r")).on(field("r.id", Long.class).eq(field("d.registration_id", Long.class)))
                .join(table("stores").as("st")).on(field("st.id", Long.class).eq(field("d.store_id", Long.class)))
                .join(table("organizations").as("o")).on(field("o.id", Long.class).eq(field("d.organization_id", Long.class)))
                .leftJoin(table("addresses").as("a")).on(field("a.id", Long.class).eq(field("st.address_id", Long.class)))
                .where(field("d.organization_id", Long.class).eq(organizationId))
                .and(field("d.id", Long.class).eq(taxDocumentId))
                .fetchOne();
        return Optional.ofNullable(header).map(row -> new InvoiceHeader(
                row.get("business_date", LocalDate.class),
                row.get("invoice_number", String.class),
                row.get("document_type", String.class),
                row.get("place_of_supply_state", String.class),
                row.get("total_taxable_amount", BigDecimal.class),
                row.get("total_tax_amount", BigDecimal.class),
                row.get("grand_total", BigDecimal.class),
                row.get("seller_gstin", String.class),
                row.get("seller_legal_name", String.class),
                row.get("seller_state_code", String.class),
                row.get("organization_name", String.class),
                row.get("seller_phone", String.class),
                row.get("seller_email", String.class),
                row.get("seller_street", String.class),
                row.get("seller_city", String.class),
                row.get("seller_postal_code", String.class)));
    }

    @Override
    public Optional<BuyerDetails> findBuyerDetails(Long organizationId, Long customerId) {
        Record buyer = dsl.select(
                        field("p.legal_name", String.class).as("buyer_legal_name"),
                        field("p.phone", String.class).as("buyer_phone"),
                        field("p.email", String.class).as("buyer_email"),
                        field("pa.line1", String.class).as("buyer_line1"),
                        field("pa.line2", String.class).as("buyer_line2"),
                        field("pa.city", String.class).as("buyer_city"),
                        field("pa.postal_code", String.class).as("buyer_postal_code"),
                        field("pa.state_code", String.class).as("buyer_state_code"))
                .from(table("parties").as("p"))
                .leftJoin(table("party_addresses").as("pa")).on(field("pa.party_id", Long.class).eq(field("p.id", Long.class)))
                .where(field("p.organization_id", Long.class).eq(organizationId))
                .and(field("p.id", Long.class).eq(customerId))
                // A legal tax document wants the billing address: prefer explicit
                // BILLING rows, then the default flag, then stable insertion order.
                .orderBy(field("pa.address_type = 'BILLING'", Boolean.class).desc(),
                        field("pa.is_default").desc(), field("pa.id").asc())
                .limit(1)
                .fetchOne();
        return Optional.ofNullable(buyer).map(row -> new BuyerDetails(
                row.get("buyer_legal_name", String.class),
                row.get("buyer_phone", String.class),
                row.get("buyer_email", String.class),
                row.get("buyer_line1", String.class),
                row.get("buyer_line2", String.class),
                row.get("buyer_city", String.class),
                row.get("buyer_postal_code", String.class),
                row.get("buyer_state_code", String.class)));
    }

    @Override
    public List<InvoiceLineDetails> findInvoiceLines(Long taxDocumentId, Long saleId) {
        return dsl.select(
                        field("l.line_no", Integer.class),
                        field("l.hsn_sac", String.class),
                        field("l.taxable_amount", BigDecimal.class),
                        field("l.cgst_rate", BigDecimal.class),
                        field("l.cgst_amount", BigDecimal.class),
                        field("l.sgst_rate", BigDecimal.class),
                        field("l.sgst_amount", BigDecimal.class),
                        field("l.igst_rate", BigDecimal.class),
                        field("l.igst_amount", BigDecimal.class),
                        field("l.cess_rate", BigDecimal.class),
                        field("l.cess_amount", BigDecimal.class),
                        field("sl.quantity", BigDecimal.class),
                        field("sl.free_quantity", BigDecimal.class),
                        field("sl.unit_price", BigDecimal.class),
                        field("sl.gross_amount", BigDecimal.class),
                        field("sl.discount_amount", BigDecimal.class),
                        field("p.name", String.class).as("product_name"),
                        field("p.product_type", String.class).as("product_type"),
                        field("u.code", String.class).as("unit_code"))
                .from(table("tax_document_lines").as("l"))
                .join(table("sale_lines").as("sl"))
                .on(field("sl.sale_id", Long.class).eq(saleId))
                .and(field("sl.line_no", Integer.class).eq(field("l.line_no", Integer.class)))
                .and(field("sl.product_id", Long.class).eq(field("l.product_id", Long.class)))
                .join(table("products").as("p")).on(field("p.id", Long.class).eq(field("sl.product_id", Long.class)))
                .join(table("product_units").as("pu")).on(field("pu.id", Long.class).eq(field("sl.product_unit_id", Long.class)))
                .join(table("units").as("u")).on(field("u.id", Long.class).eq(field("pu.unit_id", Long.class)))
                .where(field("l.tax_document_id", Long.class).eq(taxDocumentId))
                .orderBy(field("l.line_no").asc())
                .fetch(record -> new InvoiceLineDetails(
                        record.get(field("line_no", Integer.class)),
                        record.get(field("hsn_sac", String.class)),
                        record.get(field("taxable_amount", BigDecimal.class)),
                        record.get(field("cgst_rate", BigDecimal.class)),
                        record.get(field("cgst_amount", BigDecimal.class)),
                        record.get(field("sgst_rate", BigDecimal.class)),
                        record.get(field("sgst_amount", BigDecimal.class)),
                        record.get(field("igst_rate", BigDecimal.class)),
                        record.get(field("igst_amount", BigDecimal.class)),
                        record.get(field("cess_rate", BigDecimal.class)),
                        record.get(field("cess_amount", BigDecimal.class)),
                        record.get(field("quantity", BigDecimal.class)),
                        record.get(field("free_quantity", BigDecimal.class)),
                        record.get(field("unit_price", BigDecimal.class)),
                        record.get(field("gross_amount", BigDecimal.class)),
                        record.get(field("discount_amount", BigDecimal.class)),
                        record.get("product_name", String.class),
                        record.get("product_type", String.class),
                        record.get("unit_code", String.class)));
    }
}
