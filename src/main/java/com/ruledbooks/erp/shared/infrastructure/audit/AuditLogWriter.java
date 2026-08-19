package com.ruledbooks.erp.shared.infrastructure.audit;

import org.jooq.DSLContext;
import org.jooq.JSON;
import org.springframework.stereotype.Component;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Component
public class AuditLogWriter {

    private final DSLContext dsl;

    public AuditLogWriter(DSLContext dsl) {
        this.dsl = dsl;
    }

    public void write(Long organizationId,
                      Long userId,
                      String entityType,
                      Long entityId,
                      String action,
                      String beforeJson,
                      String afterJson) {
        dsl.insertInto(table("audit_logs"))
                .set(field("organization_id"), organizationId)
                .set(field("user_id"), userId)
                .set(field("entity_type"), entityType)
                .set(field("entity_id"), entityId)
                .set(field("action"), action)
                .set(field("before_json", JSON.class), toJson(beforeJson))
                .set(field("after_json", JSON.class), toJson(afterJson))
                .execute();
    }

    private JSON toJson(String json) {
        return json == null ? null : JSON.json(json);
    }
}
