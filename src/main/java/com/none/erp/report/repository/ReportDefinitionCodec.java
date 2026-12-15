package com.none.erp.report.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.report.domain.ReportDefinition;
import org.springframework.stereotype.Component;

/**
 * Serializes a {@link ReportDefinition} to/from the JSON string persisted in the
 * {@code report_definitions.definition} JSONB column. Kept as a single reusable
 * component so the persistence repository never hand-rolls JSON and the payload
 * shape stays in one place.
 *
 * <p>The engine's definition records are plain immutable records/enums, so the
 * application's shared Jackson {@link ObjectMapper} (already configured with the
 * JSR-310 module) round-trips them faithfully. Filter values are declared as
 * {@code Object}; scalars round-trip as JSON scalars, which is all the query
 * builder binds.
 */
@Component
public class ReportDefinitionCodec {

    private final ObjectMapper objectMapper;

    public ReportDefinitionCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String serialize(ReportDefinition definition) {
        try {
            return objectMapper.writeValueAsString(definition);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Failed to serialize report definition", exception);
        }
    }

    public ReportDefinition deserialize(String json) {
        try {
            return objectMapper.readValue(json, ReportDefinition.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to deserialize stored report definition", exception);
        }
    }
}
