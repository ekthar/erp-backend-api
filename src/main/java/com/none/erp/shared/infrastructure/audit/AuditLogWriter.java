package com.none.erp.shared.infrastructure.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jooq.DSLContext;
import org.jooq.JSON;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

/**
 * Persists audit snapshots into the {@code audit_logs} JSON columns.
 *
 * <p>Two guarantees live here (this is the single choke point every service writes through):
 * <ol>
 *   <li><b>Valid JSON:</b> a payload that does not parse as JSON is preserved verbatim as a
 *       JSON string instead of making PostgreSQL reject the insert.</li>
 *   <li><b>Best-effort durability:</b> a persisting audit row must never roll back the
 *       business transaction that produced it (the writer joins the caller's transaction),
 *       so persistence failures are logged loudly and swallowed. The business outcome —
 *       including its rollback — stays authoritative; an audit gap is reported for
 *       observability rather than blocking the operation.</li>
 * </ol>
 */
@Component
public class AuditLogWriter {

    private static final Logger log = LoggerFactory.getLogger(AuditLogWriter.class);

    private final DSLContext dsl;
    private final ObjectMapper objectMapper;

    public AuditLogWriter(DSLContext dsl, ObjectMapper objectMapper) {
        this.dsl = dsl;
        this.objectMapper = objectMapper;
    }

    public void write(Long organizationId,
                      Long userId,
                      String entityType,
                      Long entityId,
                      String action,
                      String beforeJson,
                      String afterJson) {
        try {
            dsl.insertInto(table("audit_logs"))
                    .set(field("organization_id"), organizationId)
                    .set(field("user_id"), userId)
                    .set(field("entity_type"), entityType)
                    .set(field("entity_id"), entityId)
                    .set(field("action"), action)
                    .set(field("before_json", JSON.class), toJson(beforeJson))
                    .set(field("after_json", JSON.class), toJson(afterJson))
                    .execute();
        } catch (Exception e) {
            // Best-effort by design: the audit trail must never fail the business action
            // it observes. Every failure is logged with full context for reconciliation.
            log.error("Audit write failed for {} {} action {} (organization {}, user {}) — "
                    + "the business action is unaffected but this audit row was not persisted",
                    entityType, entityId, action, organizationId, userId, e);
        }
    }

    private JSON toJson(String json) {
        if (json == null) {
            return null;
        }
        try {
            objectMapper.readTree(json);
            return JSON.json(json);
        } catch (JsonProcessingException e) {
            // The audit entry must reflect the payload as given, just safely encoded,
            // so an invalid snapshot is stored as a JSON string instead of failing the
            // business action that produced it.
            log.warn("Audit payload is not valid JSON; storing it as a JSON string", e);
            try {
                return JSON.json(objectMapper.writeValueAsString(json));
            } catch (JsonProcessingException serializationFailure) {
                throw new IllegalStateException("Unable to encode audit payload as JSON", serializationFailure);
            }
        }
    }
}
