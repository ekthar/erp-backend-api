package com.none.erp.weighing.application.service;

import com.none.erp.weighing.application.service.WeighingCsvParser.ParsedRow;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WeighingCsvParserTest {

    private final WeighingCsvParser parser = new WeighingCsvParser();

    @Test
    void parsesValidRowAndComputesNetWeight() {
        List<ParsedRow> rows = parser.parse("T-1,V-1,Cement,1200.500,400.500,kg,2026-08-30T10:15:00Z\n");

        assertThat(rows).hasSize(1);
        ParsedRow row = rows.get(0);
        assertThat(row.rowNumber()).isEqualTo(1);
        assertThat(row.ticketNumber()).isEqualTo("T-1");
        assertThat(row.vehicleNumber()).isEqualTo("V-1");
        assertThat(row.material()).isEqualTo("Cement");
        assertThat(row.grossWeight()).isEqualByComparingTo("1200.500");
        assertThat(row.tareWeight()).isEqualByComparingTo("400.500");
        assertThat(row.netWeight()).isEqualByComparingTo("800.000");
        assertThat(row.unit()).isEqualTo("kg");
        assertThat(row.weighedAt()).isEqualTo(OffsetDateTime.of(2026, 8, 30, 10, 15, 0, 0, ZoneOffset.UTC));
        assertThat(row.error()).isNull();
    }

    @Test
    void skipsHeaderLineAndNumbersRowsPhysically() {
        String csv = "ticket_number,vehicle_number,material,gross_weight,tare_weight,unit,weighed_at\n"
                + "T-1,V-1,Cement,1200,400,kg,2026-08-30T10:15:00Z\n"
                + "\n"
                + "T-2,V-2,Steel,900,100,kg,2026-08-30 11:00:00\n";

        List<ParsedRow> rows = parser.parse(csv);

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).rowNumber()).isEqualTo(2);
        assertThat(rows.get(1).rowNumber()).isEqualTo(4);
        assertThat(rows.get(1).weighedAt())
                .isEqualTo(OffsetDateTime.of(2026, 8, 30, 11, 0, 0, 0, ZoneOffset.UTC));
    }

    @Test
    void defaultsUnitToKilogramsWhenMissing() {
        List<ParsedRow> rows = parser.parse("T-1,V-1,Cement,1200,400, ,2026-08-30T10:15:00Z\n");

        assertThat(rows.get(0).unit()).isEqualTo("kg");
    }

    @Test
    void rejectsMissingTicketNumber() {
        List<ParsedRow> rows = parser.parse(" ,V-1,Cement,1200,400,kg,2026-08-30T10:15:00Z\n");

        assertThat(rows.get(0).error()).isEqualTo("Ticket number is required");
        assertThat(rows.get(0).netWeight()).isNull();
    }

    @Test
    void rejectsNonNumericWeights() {
        List<ParsedRow> rows = parser.parse("T-1,V-1,Cement,heavy,400,kg,2026-08-30T10:15:00Z\n");

        assertThat(rows.get(0).error()).contains("Gross weight is not a number: 'heavy'");
    }

    @Test
    void rejectsNegativeWeights() {
        List<ParsedRow> rows = parser.parse("T-1,V-1,Cement,-5,400,kg,2026-08-30T10:15:00Z\n");

        assertThat(rows.get(0).error()).isEqualTo("Gross weight must not be negative");
    }

    @Test
    void rejectsTareAboveGross() {
        List<ParsedRow> rows = parser.parse("T-1,V-1,Cement,400,500,kg,2026-08-30T10:15:00Z\n");

        assertThat(rows.get(0).error()).isEqualTo("Tare weight must not exceed gross weight");
    }

    @Test
    void rejectsUnparsableTimestamp() {
        List<ParsedRow> rows = parser.parse("T-1,V-1,Cement,1200,400,kg,yesterday\n");

        assertThat(rows.get(0).error()).contains("Weighed at must be an ISO-8601 date-time");
    }

    @Test
    void rejectsRowsWithTooFewColumns() {
        List<ParsedRow> rows = parser.parse("T-1,V-1,Cement,1200,400\n");

        assertThat(rows.get(0).error()).contains("Expected 7 columns");
        assertThat(rows.get(0).error()).contains("but found 5");
    }

    @Test
    void rejectsOverlongFieldValues() {
        String longTicket = "T".repeat(65);
        String longVehicle = "V".repeat(33);
        String longUnit = "kilograms!!";

        List<ParsedRow> rows = parser.parse(longTicket + ",V-1,C,1200,400,kg,2026-08-30T10:15:00Z\n");
        List<ParsedRow> vehicleRows = parser.parse("T-1," + longVehicle + ",C,1200,400,kg,2026-08-30T10:15:00Z\n");
        List<ParsedRow> unitRows = parser.parse("T-1,V-1,C,1200,400," + longUnit + ",2026-08-30T10:15:00Z\n");

        assertThat(rows.get(0).error()).isEqualTo("Ticket number must not exceed 64 characters");
        assertThat(vehicleRows.get(0).error()).isEqualTo("Vehicle number must not exceed 32 characters");
        assertThat(unitRows.get(0).error()).isEqualTo("Unit must not exceed 8 characters");
    }

    @Test
    void acceptsOffsetTimestampsWithTimezone() {
        List<ParsedRow> rows = parser.parse("T-1,V-1,Cement,1200,400,kg,2026-08-30T10:15:00+05:30\n");

        assertThat(rows.get(0).error()).isNull();
        assertThat(rows.get(0).weighedAt().getOffset()).isEqualTo(ZoneOffset.of("+05:30"));
    }

    @Test
    void trimsWhitespaceAroundCells() {
        List<ParsedRow> rows = parser.parse("  T-1 , V-1 , Cement , 1200 , 400 , kg , 2026-08-30T10:15:00Z \n");

        assertThat(rows.get(0).ticketNumber()).isEqualTo("T-1");
        assertThat(rows.get(0).grossWeight()).isEqualByComparingTo(new BigDecimal("1200"));
    }
}
