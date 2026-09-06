package com.none.erp.bankrecon.application.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Parses CSV bank statement exports into statement lines.
 *
 * <p>Expected columns (header line optional): {@code date,description,reference,amount}.
 * The parser is deliberately flexible, matching the WeighingCsvParser style:</p>
 * <ul>
 *   <li>a leading header row ({@code date} / {@code value date} / {@code transaction date}
 *       in the first cell) is skipped automatically;</li>
 *   <li>dates accept ISO ({@code yyyy-MM-dd}), {@code dd/MM/yyyy}, {@code dd-MM-yyyy}
 *       and {@code dd.MM.yyyy};</li>
 *   <li>amounts accept thousands separators, a currency prefix/suffix
 *       ({@code ₹}, {@code Rs.}, {@code INR}), parentheses negatives and a
 *       trailing {@code CR}/{@code DR} marker;</li>
 *   <li>quoted description fields may contain commas;</li>
 *   <li>every rule violation becomes a per-row error so one bad line never
 *       aborts the whole import.</li>
 * </ul>
 */
@Component
public class BankStatementCsvParser {

    private static final int COLUMN_COUNT = 4;

    private static final DateTimeFormatter[] DATE_FORMATS = {
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("dd.MM.yyyy")
    };

    public record ParsedRow(
            int rowNumber,
            LocalDate valueDate,
            String description,
            String referenceNo,
            BigDecimal amount,
            String error
    ) {
    }

    public List<ParsedRow> parse(String csv) {
        List<ParsedRow> rows = new ArrayList<>();
        String[] lines = csv.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.isBlank()) {
                continue;
            }
            List<String> cells = splitCsvLine(line);
            if (isHeader(cells)) {
                continue;
            }
            rows.add(parseRow(i + 1, cells));
        }
        return rows;
    }

    private boolean isHeader(List<String> cells) {
        if (cells.isEmpty()) {
            return false;
        }
        String first = cells.get(0).trim().toLowerCase(Locale.ROOT);
        return first.equals("date") || first.equals("value date") || first.equals("value_date")
                || first.equals("transaction date") || first.equals("transaction_date");
    }

    private ParsedRow parseRow(int rowNumber, List<String> cells) {
        if (cells.size() < COLUMN_COUNT) {
            return error(rowNumber, "Expected " + COLUMN_COUNT
                    + " columns (date, description, reference, amount) but found " + cells.size());
        }

        String dateCell = cells.get(0).trim();
        String description = cells.get(1).trim();
        String referenceNo = cells.get(2).trim();
        String amountCell = cells.get(3).trim();

        String error = null;
        LocalDate valueDate = null;
        if (dateCell.isEmpty()) {
            error = "Date is required";
        } else {
            try {
                valueDate = parseDate(dateCell);
            } catch (DateTimeParseException e) {
                error = "Date must be yyyy-MM-dd, dd/MM/yyyy, dd-MM-yyyy or dd.MM.yyyy: '" + dateCell + "'";
            }
        }

        BigDecimal amount = null;
        if (error == null) {
            if (amountCell.isEmpty()) {
                error = "Amount is required";
            } else {
                try {
                    amount = parseAmount(amountCell);
                } catch (NumberFormatException e) {
                    error = "Amount is not a number: '" + amountCell + "'";
                }
            }
        }
        if (error == null && amount.signum() == 0) {
            error = "Amount must not be zero";
        }
        if (error == null && description.length() > 300) {
            error = "Description must not exceed 300 characters";
        }
        if (error == null && referenceNo.length() > 60) {
            error = "Reference must not exceed 60 characters";
        }

        if (error != null) {
            return error(rowNumber, error);
        }
        return new ParsedRow(rowNumber, valueDate, description, referenceNo, amount, null);
    }

    private LocalDate parseDate(String value) {
        for (DateTimeFormatter formatter : DATE_FORMATS) {
            try {
                return LocalDate.parse(value, formatter);
            } catch (DateTimeParseException ignored) {
                // try the next supported format
            }
        }
        throw new DateTimeParseException("Unparseable date: " + value, value, 0);
    }

    /**
     * Flexible amount parsing: strips currency markers, thousands separators and
     * trailing CR/DR markers; parentheses denote a negative (money out) amount.
     */
    private BigDecimal parseAmount(String value) {
        String cleaned = value.replace(" ", "").replace("\u00a0", "");
        boolean negative = false;
        if (cleaned.startsWith("(") && cleaned.endsWith(")")) {
            negative = true;
            cleaned = cleaned.substring(1, cleaned.length() - 1);
        }
        cleaned = cleaned.replace("₹", "").replace("Rs.", "Rs").replace("Rs", "")
                .replace("INR", "").replace(",", "");
        String upper = cleaned.toUpperCase(Locale.ROOT);
        if (upper.endsWith("CR")) {
            cleaned = cleaned.substring(0, cleaned.length() - 2);
        } else if (upper.endsWith("DR")) {
            cleaned = cleaned.substring(0, cleaned.length() - 2);
            negative = true;
        }
        BigDecimal amount = new BigDecimal(cleaned);
        return negative ? amount.negate() : amount;
    }

    /** Quote-aware CSV split: a quoted field may contain commas and escaped double quotes. */
    private List<String> splitCsvLine(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                cells.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        cells.add(current.toString());
        return cells;
    }

    private ParsedRow error(int rowNumber, String message) {
        return new ParsedRow(rowNumber, null, null, null, null, message);
    }
}
