package com.none.erp.tenantdata.infrastructure.persistence.jooq;

import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.jooq.impl.DSL.cast;
import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;
import static org.jooq.impl.DSL.val;

/**
 * Tenant-data utility repository: organization-scoped reads over the whole tenant's tables
 * for the JSON export, plus the DPDP erasure statements. This is the documented exception
 * pattern used by the report providers: the tenantdata module is a cross-cutting utility
 * that reads other modules' tables directly via untyped jOOQ instead of going through
 * contracts — every table it touches is enumerated in the module-table-boundary allowlist
 * (module-table-boundary-allowlist.properties, {@code tenantdata.*} entries).
 *
 * <p>Erasure semantics (DPDP): PII of natural persons is redacted or renamed, the tenant
 * root row is deactivated but retained (FK integrity), and financial rows (sales, journal
 * entries, ...) are kept for statutory retention — only the PII carriers
 * (parties/party_addresses) and the user credentials are destroyed.</p>
 */
@Repository
public class JooqTenantDataRepository {

    private static final Table<Record> ORGANIZATIONS = table("organizations");
    private static final Table<Record> USERS = table("users");
    private static final Table<Record> ROLES = table("roles");
    private static final Table<Record> ROLE_PERMISSIONS = table("role_permissions");
    private static final Table<Record> PERMISSIONS = table("permissions");
    private static final Table<Record> PARTIES = table("parties");
    private static final Table<Record> PARTY_ADDRESSES = table("party_addresses");
    private static final Table<Record> CUSTOMERS = table("customers");
    private static final Table<Record> SUPPLIERS = table("suppliers");
    private static final Table<Record> TENANT_ERASURE_LOG = table("tenant_erasure_log");

    private final DSLContext dsl;

    public JooqTenantDataRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    // ------------------------------------------------------------------ export reads

    public Map<String, Object> findOrganization(Long organizationId) {
        return dsl.select()
                .from(ORGANIZATIONS)
                .where(field("id", Long.class).eq(organizationId))
                .fetchOptional(Record::intoMap)
                .orElse(Map.of());
    }

    /** Generic organization-scoped page over any table carrying {@code organization_id}. */
    public List<Map<String, Object>> pageOrganizationTable(Long organizationId, String tableName,
                                                           int limit, long offset) {
        return dsl.select()
                .from(table(tableName))
                .where(field("organization_id", Long.class).eq(organizationId))
                .orderBy(field("id"))
                .limit((int) offset, limit)
                .fetch(Record::intoMap);
    }

    /**
     * User page without credential columns: {@code password_hash} is deliberately never
     * selected so it cannot leak into the export.
     */
    public List<Map<String, Object>> pageUsers(Long organizationId, int limit, long offset) {
        return dsl.select(
                        field("id", Long.class),
                        field("username", String.class),
                        field("display_name", String.class),
                        field("is_active", Boolean.class),
                        field("created_at", OffsetDateTime.class),
                        field("updated_at", OffsetDateTime.class))
                .from(USERS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .orderBy(field("id"))
                .limit((int) offset, limit)
                .fetch(r -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", r.get("id", Long.class));
                    row.put("username", r.get("username", String.class));
                    row.put("display_name", r.get("display_name", String.class));
                    row.put("is_active", r.get("is_active", Boolean.class));
                    row.put("created_at", r.get("created_at", OffsetDateTime.class));
                    row.put("updated_at", r.get("updated_at", OffsetDateTime.class));
                    return row;
                });
    }

    public List<Map<String, Object>> pageRoles(Long organizationId, int limit, long offset) {
        return dsl.select()
                .from(ROLES)
                .where(field("organization_id", Long.class).eq(organizationId))
                .orderBy(field("id"))
                .limit((int) offset, limit)
                .fetch(Record::intoMap);
    }

    /** Permission codes per role id, resolved through role_permissions x permissions. */
    public Map<Long, List<String>> permissionCodesByRole(Collection<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<String>> byRole = new LinkedHashMap<>();
        dsl.select(field("role_id", Long.class), field("code", String.class))
                .from(ROLE_PERMISSIONS)
                .join(PERMISSIONS).on(field("permissions.id", Long.class).eq(field("role_permissions.permission_id", Long.class)))
                .where(field("role_id", Long.class).in(roleIds))
                .fetch(r -> byRole
                        .computeIfAbsent(r.get("role_id", Long.class), id -> new java.util.ArrayList<>())
                        .add(r.get("code", String.class)));
        return byRole;
    }

    /**
     * Party page for the customer/supplier sections: the PII lives on {@code parties}
     * (shared PK with customers/suppliers), so the party row carries the identity and the
     * subtype table's extension columns are merged under their own keys.
     */
    public List<Map<String, Object>> pagePartiesByType(Long organizationId, String partyType,
                                                       String extensionTable, int limit, long offset) {
        List<Map<String, Object>> parties = dsl.select()
                .from(PARTIES)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("party_type", String.class).eq(partyType))
                .orderBy(field("id"))
                .limit((int) offset, limit)
                .fetch(Record::intoMap);
        if (parties.isEmpty()) {
            return parties;
        }
        List<Long> partyIds = parties.stream().map(row -> (Long) row.get("id")).toList();
        Map<Long, Map<String, Object>> extensions = new LinkedHashMap<>();
        dsl.select()
                .from(table(extensionTable))
                .where(field("party_id", Long.class).in(partyIds))
                .fetch(Record::intoMap)
                .forEach(extension -> extensions.put((Long) extension.get("party_id"), extension));
        for (Map<String, Object> party : parties) {
            Map<String, Object> extension = extensions.get(party.get("id"));
            if (extension != null) {
                extension.forEach((key, value) -> party.putIfAbsent(key, value));
            }
        }
        return parties;
    }

    /** Child rows (sale_lines / journal_entry_lines) for a page of parent rows. */
    public List<Map<String, Object>> childLines(String childTable, String foreignKeyColumn,
                                                Collection<Long> parentIds) {
        if (parentIds.isEmpty()) {
            return List.of();
        }
        return dsl.select()
                .from(table(childTable))
                .where(field(foreignKeyColumn, Long.class).in(parentIds))
                .orderBy(field("id"))
                .fetch(Record::intoMap);
    }

    /** Row count for the export header (table carries organization_id). */
    public long countOrganizationTable(Long organizationId, String tableName) {
        Long count = dsl.selectCount()
                .from(table(tableName))
                .where(field("organization_id", Long.class).eq(organizationId))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    public long countPartiesByType(Long organizationId, String partyType) {
        Long count = dsl.selectCount()
                .from(PARTIES)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("party_type", String.class).eq(partyType))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    // ------------------------------------------------------------------ DPDP erasure writes

    public record ErasureCounts(int partiesRedacted, int addressesCleared, int usersDeactivated) {
    }

    /**
     * Redacts PII within one caller transaction: parties (customers + suppliers) get
     * phone/email/tax numbers nulled and names replaced by {@code REDACTED-<orgId>-<id>},
     * party addresses are cleared (NOT NULL columns become the REDACTED marker), users are
     * deactivated, renamed to {@code deleted-<orgId>-<userId>} and their password hash is
     * invalidated. Financial rows are untouched (legal retention, see class Javadoc).
     */
    public ErasureCounts eraseTenantPii(Long organizationId) {
        String namePrefix = "REDACTED-" + organizationId + "-";
        int parties = dsl.update(PARTIES)
                .setNull(field("phone"))
                .setNull(field("email"))
                .setNull(field("tax_number"))
                .set(field("legal_name"), val(namePrefix).concat(cast(field("id"), String.class)))
                .set(field("display_name"), val(namePrefix).concat(cast(field("id"), String.class)))
                .set(field("updated_at"), OffsetDateTime.now())
                .where(field("organization_id", Long.class).eq(organizationId))
                .execute();

        int addresses = dsl.update(PARTY_ADDRESSES)
                .set(field("line1"), (Object) "REDACTED")
                .setNull(field("line2"))
                .set(field("city"), (Object) "REDACTED")
                .set(field("state"), (Object) "REDACTED")
                .setNull(field("state_code"))
                .set(field("postal_code"), (Object) "REDACTED")
                .set(field("updated_at"), OffsetDateTime.now())
                .where(field("party_id", Long.class).in(
                        dsl.select(field("id", Long.class))
                                .from(PARTIES)
                                .where(field("organization_id", Long.class).eq(organizationId))))
                .execute();

        String userPrefix = "deleted-" + organizationId + "-";
        int users = dsl.update(USERS)
                .set(field("is_active", Boolean.class), false)
                .set(field("username"), val(userPrefix).concat(cast(field("id"), String.class)))
                .set(field("display_name"), val(userPrefix).concat(cast(field("id"), String.class)))
                // Invalidated, not removed: users.password_hash is NOT NULL and the marker can
                // never match a real credential hash.
                .set(field("password_hash"), (Object) "!erased")
                .set(field("updated_at"), OffsetDateTime.now())
                .where(field("organization_id", Long.class).eq(organizationId))
                .execute();

        // Tenant root row retained for FK integrity, but switched off (unusable).
        dsl.update(ORGANIZATIONS)
                .set(field("is_active", Boolean.class), false)
                .set(field("updated_at"), OffsetDateTime.now())
                .where(field("id", Long.class).eq(organizationId))
                .execute();

        return new ErasureCounts(parties, addresses, users);
    }

    /** Writes the erasure marker. summary is stored as JSONB via an explicit cast. */
    public void insertErasureLog(Long organizationId, Long requestedBy,
                                 OffsetDateTime completedAt, String summaryJson) {
        dsl.insertInto(TENANT_ERASURE_LOG)
                .set(field("organization_id", Long.class), organizationId)
                .set(field("requested_by", Long.class), requestedBy)
                .set(field("completed_at", OffsetDateTime.class), completedAt)
                .set(field("summary", org.jooq.JSONB.class), org.jooq.JSONB.valueOf(summaryJson))
                .execute();
    }
}
