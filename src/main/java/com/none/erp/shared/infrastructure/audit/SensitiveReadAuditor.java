package com.none.erp.shared.infrastructure.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Writes an audit row whenever a user reads data classified as sensitive (personal or
 * financial detail exposed through list/get responses). Unlike write-path auditing,
 * reads are high-frequency and never change state, so the recorded payload is kept
 * minimal: who read, what kind of entity, which record (or how many for a list), and
 * when. The row lands in {@code audit_logs} with action {@code SENSITIVE_READ} through
 * the shared {@link AuditLogWriter}.
 *
 * <p>Two invariants:
 * <ol>
 *   <li><b>Reads never fail because of auditing.</b> Everything — including actor
 *       resolution from {@link CurrentUserContext} — is wrapped: any failure is logged
 *       and swallowed. (The writer itself is best-effort too, so persistence issues
 *       cannot roll back or break a read either.)</li>
 *   <li><b>Request-thread scoping.</b> The actor is resolved eagerly on the calling
 *       request thread, before any hand-off, so the ThreadLocal context is read where
 *       it exists — the method is safe to call from async workers with the context
 *       missing (the row is then recorded without an actor).</li>
 * </ol>
 */
@Component
public class SensitiveReadAuditor {

    private static final Logger log = LoggerFactory.getLogger(SensitiveReadAuditor.class);
    private static final String ACTION = "SENSITIVE_READ";

    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public SensitiveReadAuditor(AuditLogWriter auditLogWriter, ObjectMapper objectMapper) {
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    /** Records a single-entity sensitive read (a get-by-id response). */
    public void recordRead(String entityType, Long entityId) {
        record(entityType, entityId, 1);
    }

    /** Records a list/page sensitive read; {@code resultCount} is the page size actually returned. */
    public void recordListRead(String entityType, long resultCount) {
        record(entityType, null, resultCount);
    }

    private void record(String entityType, Long entityId, long resultCount) {
        try {
            Long userId = CurrentUserContext.getCurrentUserId().orElse(null);
            Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElse(null);
            auditLogWriter.write(organizationId, userId, entityType, entityId, ACTION, null, payload(resultCount));
        } catch (Exception e) {
            // Auditing a read must never break the read.
            log.warn("Sensitive-read audit for {} (entity {}, count {}) could not be recorded: {}",
                    entityType, entityId, resultCount, e.getMessage());
        }
    }

    private String payload(long resultCount) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("count", resultCount);
            payload.put("readAt", Instant.now().toString());
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            // The writer tolerates non-JSON payloads by storing them as a JSON string.
            return "count=" + resultCount;
        }
    }
}
