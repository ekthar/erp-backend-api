package com.none.erp.tax.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.none.erp.tax.domain.exception.TaxExceptions;
import com.none.erp.tax.domain.model.TaxDocument;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Set;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

/**
 * Builds the provider-neutral request from server-owned tax, sale, party, and registration data.
 * Missing mandatory invoice data fails closed instead of inventing values that could create an invalid IRN.
 */
@Service
public class EInvoicePayloadFactory {
    private static final DateTimeFormatter PROVIDER_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final DSLContext dsl;
    private final ObjectMapper objectMapper;

    public EInvoicePayloadFactory(DSLContext dsl, ObjectMapper objectMapper) {
        this.dsl = dsl;
        this.objectMapper = objectMapper;
    }

    public EInvoiceProvider.SubmissionRequest create(TaxDocument document, String idempotencyKey) {
        if (document.registrationId() == null) {
            throw invalid("Tax document is missing its GST registration snapshot");
        }
        if (blank(document.customerGstin())) {
            throw invalid("Tax document is missing the customer GSTIN");
        }
        if (document.saleId() == null) {
            throw invalid("Tax document is missing its source sale");
        }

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
                .where(field("d.organization_id", Long.class).eq(document.organizationId()))
                .and(field("d.id", Long.class).eq(document.id()))
                .fetchOne();
        if (header == null) {
            throw invalid("Tax document source data is no longer available");
        }

        String sellerGstin = gstin(required(header, "seller_gstin", "seller GSTIN"), "seller GSTIN");
        String sellerState = required(header, "seller_state_code", "seller state code");
        String sellerName = required(header, "seller_legal_name", "seller legal name");
        String sellerStreet = required(header, "seller_street", "seller address");
        String sellerCity = required(header, "seller_city", "seller city");
        int sellerPin = postalCode(header.get("seller_postal_code", String.class), "seller");
        String buyerState = twoDigitState(document.placeOfSupplyState(), "place of supply state");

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
                .where(field("p.organization_id", Long.class).eq(document.organizationId()))
                .and(field("p.id", Long.class).eq(document.customerId()))
                // A legal tax document wants the billing address: prefer explicit
                // BILLING rows, then the default flag, then stable insertion order.
                .orderBy(field("pa.address_type = 'BILLING'", Boolean.class).desc(),
                        field("pa.is_default").desc(), field("pa.id").asc())
                .limit(1)
                .fetchOne();
        if (buyer == null) {
            throw invalid("Customer invoice identity and address are required for GSP submission");
        }
        String buyerName = required(buyer, "buyer_legal_name", "buyer legal name");
        String buyerStreet = required(buyer, "buyer_line1", "buyer address");
        String buyerCity = required(buyer, "buyer_city", "buyer city");
        int buyerPin = postalCode(buyer.get("buyer_postal_code", String.class), "buyer");
        String buyerStateCode = required(buyer, "buyer_state_code", "buyer state code");
        buyerStateCode = twoDigitState(buyerStateCode, "buyer state code");

        var lines = dsl.select(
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
                .on(field("sl.sale_id", Long.class).eq(document.saleId()))
                .and(field("sl.line_no", Integer.class).eq(field("l.line_no", Integer.class)))
                .and(field("sl.product_id", Long.class).eq(field("l.product_id", Long.class)))
                .join(table("products").as("p")).on(field("p.id", Long.class).eq(field("sl.product_id", Long.class)))
                .join(table("product_units").as("pu")).on(field("pu.id", Long.class).eq(field("sl.product_unit_id", Long.class)))
                .join(table("units").as("u")).on(field("u.id", Long.class).eq(field("pu.unit_id", Long.class)))
                .where(field("l.tax_document_id", Long.class).eq(document.id()))
                .orderBy(field("l.line_no").asc())
                .fetch();
        if (lines.isEmpty()) {
            throw invalid("At least one tax document line is required for GSP submission");
        }

        ObjectNode root = objectMapper.createObjectNode();
        root.put("Version", "1.1");
        ObjectNode transaction = root.putObject("TranDtls");
        transaction.put("TaxSch", "GST");
        transaction.put("SupTyp", "B2B");
        transaction.put("RegRev", "N");
        transaction.put("IgstOnIntra", "N");

        ObjectNode doc = root.putObject("DocDtls");
        doc.put("Typ", providerDocumentType(document.documentType()));
        String invoiceNumber = required(document.invoiceNumber(), "invoice number");
        if (invoiceNumber.length() > 16 || !invoiceNumber.matches("[A-Za-z1-9][A-Za-z0-9/-]{0,15}")) {
            throw invalid("Invoice number must be 1-16 characters and use the GSP-supported invoice-number format");
        }
        doc.put("No", invoiceNumber);
        doc.put("Dt", header.get("business_date", LocalDate.class).format(PROVIDER_DATE));

        ObjectNode seller = root.putObject("SellerDtls");
        seller.put("Gstin", sellerGstin);
        seller.put("LglNm", sellerName);
        seller.put("TrdNm", header.get("organization_name", String.class) == null ? sellerName : header.get("organization_name", String.class));
        seller.put("Addr1", sellerStreet);
        seller.put("Loc", sellerCity);
        seller.put("Pin", sellerPin);
        seller.put("Stcd", twoDigitState(sellerState, "seller state code"));
        optional(seller, "Ph", header.get("seller_phone", String.class));
        optional(seller, "Em", header.get("seller_email", String.class));

        ObjectNode buyerNode = root.putObject("BuyerDtls");
        buyerNode.put("Gstin", gstin(document.customerGstin(), "customer GSTIN"));
        buyerNode.put("LglNm", buyerName);
        buyerNode.put("TrdNm", buyerName);
        buyerNode.put("Pos", buyerState);
        buyerNode.put("Addr1", buyerStreet);
        optional(buyerNode, "Addr2", buyer.get("buyer_line2", String.class));
        buyerNode.put("Loc", buyerCity);
        buyerNode.put("Pin", buyerPin);
        buyerNode.put("Stcd", buyerStateCode);
        optional(buyerNode, "Ph", buyer.get("buyer_phone", String.class));
        optional(buyerNode, "Em", buyer.get("buyer_email", String.class));

        ArrayNode itemList = root.putArray("ItemList");
        ObjectNode values = root.putObject("ValDtls");
        BigDecimal taxable = moneyZero();
        BigDecimal cgst = moneyZero();
        BigDecimal sgst = moneyZero();
        BigDecimal igst = moneyZero();
        BigDecimal cess = moneyZero();
        Set<Integer> lineNumbers = new HashSet<>();
        for (Record line : lines) {
            Integer lineNo = line.get(field("line_no", Integer.class));
            if (!lineNumbers.add(lineNo)) {
                throw invalid("Duplicate sale line mapping for line " + lineNo);
            }
            BigDecimal lineTaxable = money(line.get(field("taxable_amount", BigDecimal.class)));
            BigDecimal lineCgst = money(line.get(field("cgst_amount", BigDecimal.class)));
            BigDecimal lineSgst = money(line.get(field("sgst_amount", BigDecimal.class)));
            BigDecimal lineIgst = money(line.get(field("igst_amount", BigDecimal.class)));
            BigDecimal lineCess = money(line.get(field("cess_amount", BigDecimal.class)));
            BigDecimal lineTotal = lineTaxable.add(lineCgst).add(lineSgst).add(lineIgst).add(lineCess);
            String description = required(line, "product_name", "product name");
            String hsn = required(line, "hsn_sac", "HSN/SAC");
            String unit = required(line, "unit_code", "unit code");
            ObjectNode item = itemList.addObject();
            item.put("SlNo", String.valueOf(lineNo));
            item.put("IsServc", "SERVICE".equalsIgnoreCase(line.get(field("product_type", String.class))) ? "Y" : "N");
            item.put("PrdDesc", description);
            item.put("HsnCd", hsn);
            item.put("Qty", decimal(line, "quantity", "quantity"));
            item.put("FreeQty", decimal(line, "free_quantity", "free quantity"));
            item.put("Unit", unit);
            item.put("UnitPrice", decimal(line, "unit_price", "unit price"));
            item.put("TotAmt", decimal(line, "gross_amount", "gross amount"));
            item.put("Discount", decimal(line, "discount_amount", "discount"));
            item.put("AssAmt", lineTaxable);
            BigDecimal gstRate = line.get(field("cgst_rate", BigDecimal.class))
                    .add(line.get(field("sgst_rate", BigDecimal.class)))
                    .add(line.get(field("igst_rate", BigDecimal.class)));
            item.put("GstRt", money(gstRate));
            item.put("CgstAmt", lineCgst);
            item.put("SgstAmt", lineSgst);
            item.put("IgstAmt", lineIgst);
            item.put("CesAmt", lineCess);
            item.put("TotItemVal", lineTotal);
            taxable = taxable.add(lineTaxable);
            cgst = cgst.add(lineCgst);
            sgst = sgst.add(lineSgst);
            igst = igst.add(lineIgst);
            cess = cess.add(lineCess);
        }
        taxable = money(taxable);
        cgst = money(cgst);
        sgst = money(sgst);
        igst = money(igst);
        cess = money(cess);
        BigDecimal calculatedTotal = taxable.add(cgst).add(sgst).add(igst).add(cess);
        BigDecimal expectedTaxable = money(header.get("total_taxable_amount", BigDecimal.class));
        BigDecimal expectedTax = money(header.get("total_tax_amount", BigDecimal.class));
        BigDecimal expectedGrandTotal = money(header.get("grand_total", BigDecimal.class));
        if (taxable.compareTo(expectedTaxable) != 0 || cgst.add(sgst).add(igst).add(cess).compareTo(expectedTax) != 0
                || calculatedTotal.compareTo(expectedGrandTotal) != 0) {
            throw invalid("Tax document totals do not reconcile with the source sale");
        }
        values.put("AssVal", taxable);
        values.put("CgstVal", cgst);
        values.put("SgstVal", sgst);
        values.put("IgstVal", igst);
        values.put("CesVal", cess);
        values.put("TotInvVal", expectedGrandTotal);

        try {
            return new EInvoiceProvider.SubmissionRequest(document.id(), idempotencyKey, sellerGstin,
                    objectMapper.writeValueAsString(root));
        } catch (JsonProcessingException e) {
            throw invalid("Could not serialize the GSP invoice payload");
        }
    }

    private ObjectNode optional(ObjectNode node, String name, String value) {
        if (!blank(value)) node.put(name, value);
        return node;
    }

    private String providerDocumentType(String type) {
        if ("TAX_INVOICE".equalsIgnoreCase(type)) return "INV";
        if ("CREDIT_NOTE".equalsIgnoreCase(type)) return "CRN";
        if ("DEBIT_NOTE".equalsIgnoreCase(type)) return "DBN";
        throw invalid("Unsupported e-invoice document type: " + type);
    }

    private BigDecimal decimal(Record record, String name, String label) {
        BigDecimal value = record.get(field(name, BigDecimal.class));
        if (value == null || value.signum() < 0) throw invalid("Invalid " + label);
        return value.stripTrailingZeros();
    }

    private String required(Record record, String name, String label) {
        return required(record.get(name, String.class), label);
    }

    private String required(String value, String label) {
        if (blank(value)) throw invalid("Missing " + label);
        return value.trim();
    }

    private int postalCode(String value, String party) {
        String normalized = required(value, party + " postal code");
        if (!normalized.matches("[1-9][0-9]{5}")) throw invalid("Invalid " + party + " postal code");
        return Integer.parseInt(normalized);
    }

    private String gstin(String value, String label) {
        String normalized = required(value, label).toUpperCase();
        if (!normalized.matches("[0-9]{2}[0-9A-Z]{13}")) throw invalid(label + " is not a valid GSTIN");
        return normalized;
    }

    private String twoDigitState(String value, String label) {
        String normalized = required(value, label).trim();
        if (!normalized.matches("[0-9]{1,2}") || Integer.parseInt(normalized) == 0) {
            throw invalid(label + " must be a numeric GST state code");
        }
        return String.format("%02d", Integer.parseInt(normalized));
    }

    private BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal moneyZero() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private TaxExceptions.ValidationFailed invalid(String message) {
        return new TaxExceptions.ValidationFailed(message);
    }
}
