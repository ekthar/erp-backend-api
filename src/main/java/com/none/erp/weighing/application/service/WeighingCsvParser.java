package com.none.erp.weighing.application.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Parses CSV weighbridge scale exports. Expected columns (header line optional):
 * ticket_number, vehicle_number, material, gross_weight, tare_weight, unit, weighed_at.
 * Every rule violation becomes a per-row error so one bad line never aborts the whole import.
 */
@Component
public class WeighingCsvParser {

    private static final int COLUMN_COUNT = 7;

    public record ParsedRow(
            int rowNumber,
            String ticketNumber,
            String vehicleNumber,
            String material,
            BigDecimal grossWeight,
            BigDecimal tareWeight,
            BigDecimal netWeight,
            String unit,
            OffsetDateTime weighedAt,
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
            String[] cells = line.split(",", -1);
            if (isHeader(cells)) {
                continue;
            }
            rows.add(parseRow(i + 1, cells));
        }
        return rows;
    }

    private boolean isHeader(String[] cells) {
        return cells.length > 0 && "ticket_number".equalsIgnoreCase(cells[0].trim());
    }

    private ParsedRow parseRow(int rowNumber, String[] cells) {
        if (cells.length < COLUMN_COUNT) {
            return error(rowNumber, cell(cells, 0), "Expected " + COLUMN_COUNT
                    + " columns (ticket_number, vehicle_number, material, gross_weight, tare_weight,"
                    + " unit, weighed_at) but found " + cells.length);
        }

        String ticketNumber = cell(cells, 0);
        String vehicleNumber = cell(cells, 1);
        String material = cell(cells, 2);
        String gross = cell(cells, 3);
        String tare = cell(cells, 4);
        String unit = cell(cells, 5);
        String weighedAt = cell(cells, 6);

        String error = null;
        if (ticketNumber.isEmpty()) {
            error = "Ticket number is required";
        } else if (ticketNumber.length() > 64) {
            error = "Ticket number must not exceed 64 characters";
        }

        BigDecimal grossWeight = null;
        BigDecimal tareWeight = null;
        if (error == null) {
            try {
                grossWeight = new BigDecimal(gross);
            } catch (NumberFormatException e) {
                error = "Gross weight is not a number: '" + gross + "'";
            }
        }
        if (error == null) {
            try {
                tareWeight = new BigDecimal(tare);
            } catch (NumberFormatException e) {
                error = "Tare weight is not a number: '" + tare + "'";
            }
        }
        if (error == null && grossWeight.signum() < 0) {
            error = "Gross weight must not be negative";
        }
        if (error == null && tareWeight.signum() < 0) {
            error = "Tare weight must not be negative";
        }
        if (error == null && tareWeight.compareTo(grossWeight) > 0) {
            error = "Tare weight must not exceed gross weight";
        }
        if (error == null && vehicleNumber.length() > 32) {
            error = "Vehicle number must not exceed 32 characters";
        }
        if (error == null && material.length() > 120) {
            error = "Material must not exceed 120 characters";
        }
        if (error == null && unit.length() > 8) {
            error = "Unit must not exceed 8 characters";
        }

        OffsetDateTime weighed = null;
        if (error == null) {
            try {
                weighed = parseTimestamp(weighedAt);
            } catch (DateTimeParseException e) {
                error = "Weighed at must be an ISO-8601 date-time: '" + weighedAt + "'";
            }
        }

        if (error != null) {
            return error(rowNumber, ticketNumber, error);
        }

        return new ParsedRow(
                rowNumber,
                ticketNumber,
                vehicleNumber,
                material,
                grossWeight,
                tareWeight,
                grossWeight.subtract(tareWeight),
                unit.isEmpty() ? "kg" : unit,
                weighed,
                null
        );
    }

    private OffsetDateTime parseTimestamp(String value) {
        try {
            return OffsetDateTime.parse(value);
        } catch (DateTimeParseException ignored) {
            return LocalDateTime.parse(value.replace(' ', 'T')).atOffset(ZoneOffset.UTC);
        }
    }

    private String cell(String[] cells, int index) {
        return index < cells.length ? cells[index].trim() : "";
    }

    private ParsedRow error(int rowNumber, String ticketNumber, String message) {
        return new ParsedRow(rowNumber, ticketNumber, null, null, null, null, null, null, null, message);
    }
}
