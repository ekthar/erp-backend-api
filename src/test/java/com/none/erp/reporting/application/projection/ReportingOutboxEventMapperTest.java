package com.none.erp.reporting.application.projection;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the reporting mapper parses a real SALE_COMPLETED outbox payload (the exact shape
 * emitted by SaleService.toSaleEventJson) into the reporting-local input records.
 */
class ReportingOutboxEventMapperTest {

    private final ReportingOutboxEventMapper mapper = new ReportingOutboxEventMapper(new ObjectMapper());

    // Mirrors SaleService.toSaleEventJson exactly: LocalDate businessDate as ISO string, numeric measures.
    private static final String SALE_COMPLETED_JSON = """
            {
              "eventType": "SALE_COMPLETED",
              "saleId": 501,
              "saleNo": "S-0001",
              "storeId": 9,
              "businessDate": "2026-08-28",
              "currency": "INR",
              "subtotal": 100.00,
              "discountAmount": 10.00,
              "taxAmount": 9.00,
              "grandTotal": 99.00,
              "lines": [
                {
                  "productId": 71,
                  "productVariantId": null,
                  "productUnitId": 3,
                  "quantity": 2.000,
                  "freeQuantity": 0.000,
                  "unitPrice": 50.00,
                  "grossAmount": 100.00,
                  "discountAmount": 10.00,
                  "taxableAmount": 90.00,
                  "taxAmount": 9.00,
                  "netAmount": 99.00,
                  "costAmount": 60.00,
                  "marginAmount": 30.00,
                  "lineNo": 1
                }
              ]
            }
            """;

    @Test
    void parsesSaleCompletedPayloadIntoReportingInputRecords() {
        ReportingEventEnvelope envelope = mapper.toEnvelope(
                42L, 7L, "SALE_COMPLETED", "SALE", 501L, OffsetDateTime.now(), SALE_COMPLETED_JSON);

        assertThat(envelope.outboxEventId()).isEqualTo(42L);
        assertThat(envelope.organizationId()).isEqualTo(7L);
        assertThat(envelope.eventType()).isEqualTo("SALE_COMPLETED");

        SaleCompletedReadModel sale = envelope.payloadAs(SaleCompletedReadModel.class);
        assertThat(sale).isNotNull();
        assertThat(sale.saleId()).isEqualTo(501L);
        assertThat(sale.saleNo()).isEqualTo("S-0001");
        assertThat(sale.storeId()).isEqualTo(9L);
        assertThat(sale.businessDate()).isEqualTo(LocalDate.of(2026, 8, 28));
        assertThat(sale.currency()).isEqualTo("INR");
        assertThat(sale.subtotal()).isEqualByComparingTo("100.00");
        assertThat(sale.discountAmount()).isEqualByComparingTo("10.00");
        assertThat(sale.taxAmount()).isEqualByComparingTo("9.00");
        assertThat(sale.grandTotal()).isEqualByComparingTo("99.00");

        assertThat(sale.lines()).hasSize(1);
        SaleCompletedReadModel.Line line = sale.lines().get(0);
        assertThat(line.productId()).isEqualTo(71L);
        assertThat(line.productUnitId()).isEqualTo(3L);
        assertThat(line.quantity()).isEqualByComparingTo("2.000");
        assertThat(line.netAmount()).isEqualByComparingTo("99.00");
        assertThat(line.taxAmount()).isEqualByComparingTo("9.00");
        assertThat(line.costAmount()).isEqualByComparingTo("60.00");
        assertThat(line.marginAmount()).isEqualByComparingTo("30.00");
    }

    @Test
    void unknownEventTypeYieldsNullPayload() {
        ReportingEventEnvelope envelope = mapper.toEnvelope(
                1L, 7L, "SomeFutureEvent", "OTHER", 1L, OffsetDateTime.now(), "{\"foo\":1}");
        assertThat(envelope.payload()).isNull();
        assertThat(envelope.payloadAs(SaleCompletedReadModel.class)).isNull();
    }

    @Test
    void nullPayloadDoesNotThrow() {
        ReportingEventEnvelope envelope = mapper.toEnvelope(
                1L, 7L, "SALE_COMPLETED", "SALE", 1L, OffsetDateTime.now(), null);
        assertThat(envelope.payload()).isNull();
    }

    @Test
    void missingLineMeasuresDefaultToZero() {
        String json = """
                {"eventType":"SALE_COMPLETED","saleId":1,"saleNo":"S","storeId":1,
                 "businessDate":"2026-01-01","currency":"INR","subtotal":10,
                 "lines":[{"productId":5,"productUnitId":2,"quantity":1}]}
                """;
        SaleCompletedReadModel sale = mapper.parseSaleCompleted(json);
        assertThat(sale.discountAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(sale.lines().get(0).netAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(sale.lines().get(0).costAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }
}
