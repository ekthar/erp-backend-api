package com.none.erp.tax.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.none.erp.tax.domain.exception.TaxExceptions;
import com.none.erp.tax.domain.model.TaxDocument;
import com.none.erp.tax.domain.repository.EInvoiceSourceRepository;
import com.none.erp.tax.domain.repository.EInvoiceSourceRepository.BuyerDetails;
import com.none.erp.tax.domain.repository.EInvoiceSourceRepository.InvoiceHeader;
import com.none.erp.tax.domain.repository.EInvoiceSourceRepository.InvoiceLineDetails;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Builds the provider-neutral request from server-owned tax, sale, party, and registration data.
 * Missing mandatory invoice data fails closed instead of inventing values that could create an invalid IRN.
 */
@Service
public class EInvoicePayloadFactory {
    private static final DateTimeFormatter PROVIDER_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final EInvoiceSourceRepository sourceRepository;
    private final ObjectMapper objectMapper;

    public EInvoicePayloadFactory(EInvoiceSourceRepository sourceRepository, ObjectMapper objectMapper) {
        this.sourceRepository = sourceRepository;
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

        InvoiceHeader header = sourceRepository.findInvoiceHeader(document.organizationId(), document.id())
                .orElseThrow(() -> invalid("Tax document source data is no longer available"));

        String sellerGstin = gstin(required(header.sellerGstin(), "seller GSTIN"), "seller GSTIN");
        String sellerState = required(header.sellerStateCode(), "seller state code");
        String sellerName = required(header.sellerLegalName(), "seller legal name");
        String sellerStreet = required(header.sellerStreet(), "seller address");
        String sellerCity = required(header.sellerCity(), "seller city");
        int sellerPin = postalCode(header.sellerPostalCode(), "seller");
        String buyerState = twoDigitState(document.placeOfSupplyState(), "place of supply state");

        BuyerDetails buyer = sourceRepository.findBuyerDetails(document.organizationId(), document.customerId())
                .orElseThrow(() -> invalid("Customer invoice identity and address are required for GSP submission"));
        String buyerName = required(buyer.legalName(), "buyer legal name");
        String buyerStreet = required(buyer.line1(), "buyer address");
        String buyerCity = required(buyer.city(), "buyer city");
        int buyerPin = postalCode(buyer.postalCode(), "buyer");
        String buyerStateCode = required(buyer.stateCode(), "buyer state code");
        buyerStateCode = twoDigitState(buyerStateCode, "buyer state code");

        List<InvoiceLineDetails> lines = sourceRepository.findInvoiceLines(document.id(), document.saleId());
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
        doc.put("Dt", header.businessDate().format(PROVIDER_DATE));

        ObjectNode seller = root.putObject("SellerDtls");
        seller.put("Gstin", sellerGstin);
        seller.put("LglNm", sellerName);
        seller.put("TrdNm", header.organizationName() == null ? sellerName : header.organizationName());
        seller.put("Addr1", sellerStreet);
        seller.put("Loc", sellerCity);
        seller.put("Pin", sellerPin);
        seller.put("Stcd", twoDigitState(sellerState, "seller state code"));
        optional(seller, "Ph", header.sellerPhone());
        optional(seller, "Em", header.sellerEmail());

        ObjectNode buyerNode = root.putObject("BuyerDtls");
        buyerNode.put("Gstin", gstin(document.customerGstin(), "customer GSTIN"));
        buyerNode.put("LglNm", buyerName);
        buyerNode.put("TrdNm", buyerName);
        buyerNode.put("Pos", buyerState);
        buyerNode.put("Addr1", buyerStreet);
        optional(buyerNode, "Addr2", buyer.line2());
        buyerNode.put("Loc", buyerCity);
        buyerNode.put("Pin", buyerPin);
        buyerNode.put("Stcd", buyerStateCode);
        optional(buyerNode, "Ph", buyer.phone());
        optional(buyerNode, "Em", buyer.email());

        ArrayNode itemList = root.putArray("ItemList");
        ObjectNode values = root.putObject("ValDtls");
        BigDecimal taxable = moneyZero();
        BigDecimal cgst = moneyZero();
        BigDecimal sgst = moneyZero();
        BigDecimal igst = moneyZero();
        BigDecimal cess = moneyZero();
        Set<Integer> lineNumbers = new HashSet<>();
        for (InvoiceLineDetails line : lines) {
            Integer lineNo = line.lineNo();
            if (!lineNumbers.add(lineNo)) {
                throw invalid("Duplicate sale line mapping for line " + lineNo);
            }
            BigDecimal lineTaxable = money(line.taxableAmount());
            BigDecimal lineCgst = money(line.cgstAmount());
            BigDecimal lineSgst = money(line.sgstAmount());
            BigDecimal lineIgst = money(line.igstAmount());
            BigDecimal lineCess = money(line.cessAmount());
            BigDecimal lineTotal = lineTaxable.add(lineCgst).add(lineSgst).add(lineIgst).add(lineCess);
            String description = required(line.productName(), "product name");
            String hsn = required(line.hsnSac(), "HSN/SAC");
            String unit = required(line.unitCode(), "unit code");
            ObjectNode item = itemList.addObject();
            item.put("SlNo", String.valueOf(lineNo));
            item.put("IsServc", "SERVICE".equalsIgnoreCase(line.productType()) ? "Y" : "N");
            item.put("PrdDesc", description);
            item.put("HsnCd", hsn);
            item.put("Qty", decimal(line.quantity(), "quantity"));
            item.put("FreeQty", decimal(line.freeQuantity(), "free quantity"));
            item.put("Unit", unit);
            item.put("UnitPrice", decimal(line.unitPrice(), "unit price"));
            item.put("TotAmt", decimal(line.grossAmount(), "gross amount"));
            item.put("Discount", decimal(line.discountAmount(), "discount"));
            item.put("AssAmt", lineTaxable);
            BigDecimal gstRate = line.cgstRate().add(line.sgstRate()).add(line.igstRate());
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
        BigDecimal expectedTaxable = money(header.totalTaxableAmount());
        BigDecimal expectedTax = money(header.totalTaxAmount());
        BigDecimal expectedGrandTotal = money(header.grandTotal());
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

    private BigDecimal decimal(BigDecimal value, String label) {
        if (value == null || value.signum() < 0) throw invalid("Invalid " + label);
        return value.stripTrailingZeros();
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
