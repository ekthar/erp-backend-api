package com.none.erp.tax.infrastructure.persistence.jooq;

import com.none.erp.tax.application.dto.TaxDto;
import com.none.erp.tax.domain.model.TaxDocument;
import com.none.erp.tax.domain.model.TaxDocumentStatus;
import com.none.erp.tax.domain.repository.TaxDocumentRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqTaxDocumentRepository implements TaxDocumentRepository {

    private final DSLContext dsl;

    public JooqTaxDocumentRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public boolean existsBySaleId(Long organizationId, Long saleId) {
        return dsl.fetchExists(dsl.selectOne()
                .from(table("tax_documents"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("sale_id", Long.class).eq(saleId)));
    }

    @Override
    public TaxDocument create(Long organizationId, Long storeId, Long customerId, Long saleId,
                              Long registrationId, String customerGstin,
                              String documentType, String invoiceNumber, String placeOfSupplyState,
                              BigDecimal totalTaxableAmount, BigDecimal totalTaxAmount) {
        Record record = dsl.insertInto(table("tax_documents"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("store_id", Long.class), storeId)
                .set(field("customer_id", Long.class), customerId)
                .set(field("sale_id", Long.class), saleId)
                .set(field("registration_id", Long.class), registrationId)
                .set(field("customer_gstin", String.class), customerGstin)
                .set(field("document_type", String.class), documentType)
                .set(field("invoice_number", String.class), invoiceNumber)
                .set(field("place_of_supply_state", String.class), placeOfSupplyState)
                .set(field("total_taxable_amount", BigDecimal.class), totalTaxableAmount)
                .set(field("total_tax_amount", BigDecimal.class), totalTaxAmount)
                .set(field("status", String.class), TaxDocumentStatus.GENERATED.code())
                .set(field("version", Long.class), 0L)
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Tax document was not created");
        }
        Long id = record.get(field("id", Long.class));
        return findById(organizationId, id).orElseThrow();
    }

    @Override
    public void createLines(Long taxDocumentId, List<TaxDto.LineResult> lines) {
        for (int i = 0; i < lines.size(); i++) {
            TaxDto.LineResult line = lines.get(i);
            dsl.insertInto(table("tax_document_lines"))
                    .set(field("tax_document_id", Long.class), taxDocumentId)
                    .set(field("line_no", Integer.class), i + 1)
                    .set(field("product_id", Long.class), line.productId())
                    .set(field("hsn_sac", String.class), line.hsnSac())
                    .set(field("tax_category_code", String.class), line.categoryCode())
                    .set(field("taxable_amount", BigDecimal.class), line.taxableAmount())
                    .set(field("cgst_rate", BigDecimal.class), line.cgstRate())
                    .set(field("cgst_amount", BigDecimal.class), line.cgst())
                    .set(field("sgst_rate", BigDecimal.class), line.sgstRate())
                    .set(field("sgst_amount", BigDecimal.class), line.sgst())
                    .set(field("igst_rate", BigDecimal.class), line.igstRate())
                    .set(field("igst_amount", BigDecimal.class), line.igst())
                    .set(field("cess_rate", BigDecimal.class), line.cessRate())
                    .set(field("cess_amount", BigDecimal.class), line.cess())
                    .execute();
        }
    }

    @Override
    public Optional<TaxDocument> findById(Long organizationId, Long id) {
        return dsl.select(
                        field("id", Long.class),
                        field("organization_id", Long.class),
                        field("store_id", Long.class),
                        field("customer_id", Long.class),
                        field("sale_id", Long.class),
                        field("registration_id", Long.class),
                        field("customer_gstin", String.class),
                        field("document_type", String.class),
                        field("invoice_number", String.class),
                        field("place_of_supply_state", String.class),
                        field("total_taxable_amount", BigDecimal.class),
                        field("total_tax_amount", BigDecimal.class),
                        field("status", String.class),
                        field("version", Long.class))
                .from(table("tax_documents"))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("id", Long.class).eq(id))
                .fetchOptional(r -> new TaxDocument(
                        r.get(field("id", Long.class)),
                        r.get(field("organization_id", Long.class)),
                        r.get(field("store_id", Long.class)),
                        r.get(field("customer_id", Long.class)),
                        r.get(field("sale_id", Long.class)),
                        r.get(field("registration_id", Long.class)),
                        r.get(field("customer_gstin", String.class)),
                        r.get(field("document_type", String.class)),
                        r.get(field("invoice_number", String.class)),
                        r.get(field("place_of_supply_state", String.class)),
                        r.get(field("total_taxable_amount", BigDecimal.class)),
                        r.get(field("total_tax_amount", BigDecimal.class)),
                        r.get(field("status", String.class)),
                        r.get(field("version", Long.class))));
    }

    @Override
    public boolean updateStatus(Long organizationId, Long id, String newStatus, Long expectedVersion) {
        return dsl.update(table("tax_documents"))
                .set(field("status", String.class), newStatus)
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(id))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute() == 1;
    }

    @Override
    public boolean updateTotals(Long organizationId, Long id, BigDecimal taxableAmount, BigDecimal taxAmount, Long expectedVersion) {
        return dsl.update(table("tax_documents"))
                .set(field("total_taxable_amount", BigDecimal.class), taxableAmount)
                .set(field("total_tax_amount", BigDecimal.class), taxAmount)
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(id))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute() == 1;
    }

    @Override
    public void replaceLines(Long taxDocumentId, List<TaxDto.LineResult> lines) {
        dsl.deleteFrom(table("tax_document_lines"))
                .where(field("tax_document_id", Long.class).eq(taxDocumentId))
                .execute();
        createLines(taxDocumentId, lines);
    }

    @Override
    public void writeEvent(Long documentId, String eventType, String irn, String errorMessage, String detail) {
        dsl.insertInto(table("tax_document_events"))
                .set(field("tax_document_id", Long.class), documentId)
                .set(field("event_type", String.class), eventType)
                .set(field("response_code", String.class), irn)
                .set(field("response_message", String.class), errorMessage == null ? detail : errorMessage)
                .set(field("response_json", String.class), detail)
                .execute();
    }

    @Override
    public String nextInvoiceNumber(Long organizationId, Long storeId, Long registrationId, LocalDate businessDate) {
        String fy = businessDate.getMonthValue() >= 4
                ? businessDate.getYear() + "-" + (businessDate.getYear() + 1)
                : (businessDate.getYear() - 1) + "-" + businessDate.getYear();
        Record r = dsl.fetchOne(
                "INSERT INTO invoice_number_sequences (organization_id, store_id, register_id,"
                        + " financial_year, next_sequence) VALUES (?, ?, ?, ?, 2) ON CONFLICT"
                        + " (organization_id, store_id, register_id, financial_year) DO UPDATE SET"
                        + " next_sequence = invoice_number_sequences.next_sequence + 1 RETURNING"
                        + " next_sequence - 1 AS allocated",
                organizationId, storeId, registrationId, fy);
        Long n = r == null ? null : r.get(field("allocated", Long.class));
        if (n == null) {
            throw new IllegalStateException("Invoice number was not allocated");
        }
        return "INV/" + fy + "/" + storeId + "/" + registrationId + "/" + String.format("%06d", n);
    }
}
