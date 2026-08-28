package com.none.erp.reporting.application.projection;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Maps a transactional-outbox row into a reporting-owned {@link ReportingEventEnvelope}.
 *
 * <p>This is the reporting module's ONLY coupling to the event transport: it reads the
 * outbox row shape ({@code eventType}/{@code payload} JSON/{@code organizationId}/
 * {@code occurredAt}) and parses the payload into reporting-local input records. It never
 * reads an operational table; the payload string is the event source. If EPIC-C's boundary
 * guard flags {@code outbox_events}, this read is the documented event-transport read
 * (analogous to how the old dashboard was allowlisted), NOT an operational cross-module read.</p>
 */
@Component
public class ReportingOutboxEventMapper {

    /** Event types this mapper knows how to parse into a typed payload today. */
    public static final String SALE_COMPLETED = "SALE_COMPLETED";

    private final ObjectMapper objectMapper;

    public ReportingOutboxEventMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Builds an envelope from raw outbox-row fields. The {@code payloadJson} is parsed into a
     * reporting-local payload record when the event type is recognized; otherwise the payload is
     * left {@code null} so a skeleton projector may still act on the metadata (or ignore it).
     */
    public ReportingEventEnvelope toEnvelope(
            Long outboxEventId,
            Long organizationId,
            String eventType,
            String aggregateType,
            Long aggregateId,
            OffsetDateTime occurredAt,
            String payloadJson
    ) {
        Object payload = parsePayload(eventType, payloadJson);
        return new ReportingEventEnvelope(
                outboxEventId, organizationId, eventType, aggregateType, aggregateId, occurredAt, payload);
    }

    private Object parsePayload(String eventType, String payloadJson) {
        if (payloadJson == null || payloadJson.isBlank()) {
            return null;
        }
        if (SALE_COMPLETED.equals(eventType)) {
            return parseSaleCompleted(payloadJson);
        }
        // Unknown/not-yet-emitted event types (e.g. future EPIC-D payment/inventory events)
        // carry no typed payload here; their projectors activate once those types are wired.
        return null;
    }

    /**
     * Parses a {@code SALE_COMPLETED} payload using the exact shape emitted by
     * {@code SaleService.toSaleEventJson}: {@code saleId, saleNo, storeId, businessDate,
     * currency, subtotal, discountAmount, taxAmount, grandTotal, lines[]}.
     */
    public SaleCompletedReadModel parseSaleCompleted(String payloadJson) {
        try {
            JsonNode root = objectMapper.readTree(payloadJson);
            List<SaleCompletedReadModel.Line> lines = new ArrayList<>();
            JsonNode lineNodes = root.get("lines");
            if (lineNodes != null && lineNodes.isArray()) {
                for (JsonNode line : lineNodes) {
                    lines.add(new SaleCompletedReadModel.Line(
                            asLong(line, "productId"),
                            asLong(line, "productUnitId"),
                            asDecimal(line, "quantity"),
                            asDecimal(line, "netAmount"),
                            asDecimal(line, "taxAmount"),
                            asDecimal(line, "costAmount"),
                            asDecimal(line, "marginAmount")
                    ));
                }
            }
            return new SaleCompletedReadModel(
                    asLong(root, "saleId"),
                    asText(root, "saleNo"),
                    asLong(root, "storeId"),
                    asDate(root, "businessDate"),
                    asText(root, "currency"),
                    asDecimal(root, "subtotal"),
                    asDecimal(root, "discountAmount"),
                    asDecimal(root, "taxAmount"),
                    asDecimal(root, "grandTotal"),
                    lines
            );
        } catch (IOException exception) {
            throw new IllegalArgumentException("Unable to parse SALE_COMPLETED payload", exception);
        }
    }

    private Long asLong(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asLong();
    }

    private String asText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private BigDecimal asDecimal(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return BigDecimal.ZERO;
        }
        return new BigDecimal(value.asText());
    }

    private LocalDate asDate(JsonNode node, String field) {
        String text = asText(node, field);
        return text == null ? null : LocalDate.parse(text);
    }
}
