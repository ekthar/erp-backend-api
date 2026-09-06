package com.none.erp.tax.gstr.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.tax.gstr.domain.exception.GstrExceptions;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Tolerant parser for GSTR-2B portal JSON. Accepts the pragmatic subset:
 * <pre>
 * { "b2b":  [ { "ctin": "27AAAAA0000A1Z5",
 *               "inv": [ { "inum": "INV/1", "idt": "dd-mm-yyyy", "val": 118.00, "pos": "27",
 *                          "itms": [ { "num": 1,
 *                                      "itm_det": { "rt": 18, "txval": 100.00,
 *                                                   "iamt": 18.00, "camt": 0, "samt": 0, "csamt": 0 } } ] } ] } ] }
 * </pre>
 * Tolerances: the root may wrap the sections under {@code data}; sections {@code b2b}, {@code b2ba},
 * {@code cdnr}, {@code cdnra} are flattened (credit/debit notes carry their array under {@code nt}
 * with the note number/date in {@code nt_num}/{@code nt_dt}); each {@code itms} entry may nest its
 * amounts under {@code itm_det} or carry them flat ({@code rt}, {@code txval}, {@code iamt},
 * {@code camt}, {@code samt}, {@code csamt}); several portal date formats are accepted.
 * Anything else fails with a 400 and a clear message.
 */
@Component
public class Gstr2bParser {

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("dd-MMM-yy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH));

    private static final String[] SECTIONS = {"b2b", "b2ba", "cdnr", "cdnra"};

    private final ObjectMapper objectMapper;

    public Gstr2bParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ParsedGstr2b parse(String json) {
        JsonNode root;
        try {
            root = objectMapper.readTree(json);
        } catch (Exception e) {
            throw new GstrExceptions.ImportParseFailed(
                    "GSTR-2B payload is not valid JSON: " + e.getMessage(), e);
        }
        if (root == null || !root.isObject()) {
            throw new GstrExceptions.ImportParseFailed("GSTR-2B payload must be a JSON object");
        }
        JsonNode data = root.has("data") && root.get("data").isObject() ? root.get("data") : root;

        boolean anySectionPresent = false;
        List<ParsedInvoice> invoices = new ArrayList<>();
        int skipped = 0;
        for (String section : SECTIONS) {
            JsonNode entries = data.get(section);
            if (entries == null || !entries.isArray()) {
                continue;
            }
            anySectionPresent = true;
            String docType = section.toUpperCase(Locale.ROOT);
            for (JsonNode entry : entries) {
                if (entry == null || !entry.isObject()) {
                    skipped++;
                    continue;
                }
                try {
                    invoices.addAll(parseEntry(entry, docType));
                } catch (GstrExceptions.ImportParseFailed e) {
                    throw e;
                } catch (Exception e) {
                    skipped++;
                }
            }
        }
        if (!anySectionPresent) {
            throw new GstrExceptions.ImportParseFailed(
                    "Unrecognized GSTR-2B payload: no b2b/b2ba/cdnr/cdnra sections found");
        }
        if (invoices.isEmpty()) {
            throw new GstrExceptions.ImportParseFailed(
                    "No invoices could be parsed from the GSTR-2B payload"
                    + (skipped > 0 ? " (" + skipped + " malformed entr(ies) skipped)" : ""));
        }
        return summarize(invoices, json);
    }

    private List<ParsedInvoice> parseEntry(JsonNode entry, String docType) {
        String gstin = text(entry, "ctin");
        JsonNode invArray = entry.has("inv") ? entry.get("inv") : entry.get("nt");
        List<ParsedInvoice> parsed = new ArrayList<>();
        if (gstin == null || gstin.isBlank() || invArray == null || !invArray.isArray()) {
            return parsed;
        }
        for (JsonNode inv : invArray) {
            if (inv == null || !inv.isObject()) {
                continue;
            }
            String invoiceNo = firstText(inv, "nt_num", "inum", "nt");
            String dateText = firstText(inv, "idt", "nt_dt", "ndt");
            LocalDate invoiceDate = parseDate(dateText);
            if (invoiceNo == null || invoiceNo.isBlank() || invoiceDate == null) {
                continue;
            }
            BigDecimal taxable = BigDecimal.ZERO;
            BigDecimal igst = BigDecimal.ZERO;
            BigDecimal cgst = BigDecimal.ZERO;
            BigDecimal sgst = BigDecimal.ZERO;
            BigDecimal cess = BigDecimal.ZERO;
            JsonNode itms = inv.get("itms");
            if (itms != null && itms.isArray()) {
                for (JsonNode item : itms) {
                    JsonNode detail = item != null && item.has("itm_det") && item.get("itm_det").isObject()
                            ? item.get("itm_det")
                            : item;
                    taxable = taxable.add(decimal(detail, "txval"));
                    igst = igst.add(decimal(detail, "iamt"));
                    cgst = cgst.add(decimal(detail, "camt"));
                    sgst = sgst.add(decimal(detail, "samt"));
                    cess = cess.add(decimal(detail, "csamt"));
                }
            }
            String pos = text(inv, "pos");
            if (pos == null || pos.isBlank()) {
                pos = gstin.length() >= 2 ? gstin.substring(0, 2) : null;
            }
            BigDecimal invoiceValue = decimal(inv, "val");
            if (invoiceValue.signum() == 0) {
                invoiceValue = taxable.add(igst).add(cgst).add(sgst).add(cess);
            }
            parsed.add(new ParsedInvoice(gstin.trim(), invoiceNo.trim(), invoiceDate, taxable,
                    igst, cgst, sgst, cess, pos, docType, invoiceValue));
        }
        return parsed;
    }

    private ParsedGstr2b summarize(List<ParsedInvoice> invoices, String rawPayload) {
        BigDecimal totalTaxable = BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;
        for (ParsedInvoice invoice : invoices) {
            totalTaxable = totalTaxable.add(invoice.taxableValue());
            totalTax = totalTax.add(invoice.igst()).add(invoice.cgst()).add(invoice.sgst()).add(invoice.cess());
        }
        return new ParsedGstr2b(List.copyOf(invoices), invoices.size(), totalTaxable, totalTax, rawPayload);
    }

    private static LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        for (DateTimeFormatter formatter : DATE_FORMATS) {
            try {
                return LocalDate.parse(value.trim(), formatter);
            } catch (Exception ignored) {
                // try the next tolerated format
            }
        }
        return null;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            String value = text(node, field);
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static BigDecimal decimal(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || value.isNull()) {
            return BigDecimal.ZERO;
        }
        if (value.isNumber()) {
            return value.decimalValue();
        }
        try {
            return new BigDecimal(value.asText().trim().replace(",", ""));
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    /** One invoice-level row flattened from the portal JSON. */
    public record ParsedInvoice(
            String gstin,
            String invoiceNo,
            LocalDate invoiceDate,
            BigDecimal taxableValue,
            BigDecimal igst,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal cess,
            String placeOfSupply,
            String docType,
            BigDecimal invoiceValue
    ) { }

    public record ParsedGstr2b(
            List<ParsedInvoice> invoices,
            int invoiceCount,
            BigDecimal totalTaxable,
            BigDecimal totalTax,
            String rawPayload
    ) { }
}
