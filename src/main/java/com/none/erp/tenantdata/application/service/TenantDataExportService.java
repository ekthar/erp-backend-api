package com.none.erp.tenantdata.application.service;

import com.fasterxml.jackson.core.JsonEncoding;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.tenantdata.infrastructure.persistence.jooq.JooqTenantDataRepository;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongFunction;

/**
 * Streams a full JSON export of the caller organization's data. One section per domain,
 * in a fixed order, every query organization-scoped. Large tables are streamed into their
 * JSON array in chunks of {@link #CHUNK_SIZE} rows so a multi-million-row tenant export
 * never materializes in memory; nested children (sale lines, journal entry lines, role
 * permissions) are attached per chunk.
 *
 * <p>Structure: {@code { header: {organizationId, generatedAt, domains, rowCounts},
 * organization: {...}, users: [...], ... }}. Password hashes are never selected.
 * {@code ?domains=sales,customers} restricts the sections (unknown names are a 400).</p>
 */
@Service
public class TenantDataExportService {

    static final int CHUNK_SIZE = 1000;

    /** Fixed section order; the {@code domains} filter keeps a subset of this order. */
    static final List<String> ALL_DOMAINS = List.of(
            "organization", "users", "roles", "stores", "registers", "customers", "suppliers",
            "products", "price_lists", "sales", "payments", "refunds", "journal_entries",
            "chart_of_accounts", "subscriptions");

    private final JooqTenantDataRepository repository;
    private final ObjectMapper objectMapper;

    public TenantDataExportService(JooqTenantDataRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    /**
     * Streams the export document. The caller organization is always the authenticated
     * organization — a super administrator exporting without an organization context is
     * rejected like any other caller (the export is tenant-scoped by construction).
     */
    public void export(String domainsCsv, OutputStream out) throws IOException {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
        List<String> domains = resolveDomains(domainsCsv);

        try (JsonGenerator generator = objectMapper.getFactory().createGenerator(out, JsonEncoding.UTF8)) {
            generator.writeStartObject();
            generator.writeObjectField("header", new ExportHeader(
                    organizationId, OffsetDateTime.now(), domains, rowCounts(organizationId, domains)));
            for (String domain : domains) {
                writeDomain(generator, domain, organizationId);
            }
            generator.writeEndObject();
        }
    }

    List<String> resolveDomains(String domainsCsv) {
        // Absent filter = full export; an explicit blank filter is a caller mistake.
        if (domainsCsv == null) {
            return ALL_DOMAINS;
        }
        if (domainsCsv.isBlank()) {
            throw new IllegalArgumentException("At least one export domain must be requested");
        }
        List<String> resolved = new ArrayList<>();
        for (String requested : domainsCsv.split(",")) {
            String domain = requested.trim().toLowerCase();
            if (domain.isEmpty()) {
                continue;
            }
            if (!ALL_DOMAINS.contains(domain)) {
                throw new IllegalArgumentException("Unknown export domain '" + domain
                        + "'. Supported domains: " + ALL_DOMAINS);
            }
            if (!resolved.contains(domain)) {
                resolved.add(domain);
            }
        }
        if (resolved.isEmpty()) {
            throw new IllegalArgumentException("At least one export domain must be requested");
        }
        // The organization header section is always part of the export.
        resolved.remove("organization");
        resolved.add(0, "organization");
        return resolved;
    }

    private Map<String, Long> rowCounts(Long organizationId, List<String> domains) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String domain : domains) {
            counts.put(domain, rowCount(organizationId, domain));
        }
        return counts;
    }

    private long rowCount(Long organizationId, String domain) {
        return switch (domain) {
            case "organization" -> 1L;
            case "users" -> repository.countOrganizationTable(organizationId, "users");
            case "roles" -> repository.countOrganizationTable(organizationId, "roles");
            case "stores" -> repository.countOrganizationTable(organizationId, "stores");
            case "registers" -> repository.countOrganizationTable(organizationId, "registers");
            case "customers" -> repository.countPartiesByType(organizationId, "CUSTOMER");
            case "suppliers" -> repository.countPartiesByType(organizationId, "SUPPLIER");
            case "products" -> repository.countOrganizationTable(organizationId, "products");
            case "price_lists" -> repository.countOrganizationTable(organizationId, "price_lists");
            case "sales" -> repository.countOrganizationTable(organizationId, "sales");
            case "payments" -> repository.countOrganizationTable(organizationId, "payments");
            case "refunds" -> repository.countOrganizationTable(organizationId, "refunds");
            case "journal_entries" -> repository.countOrganizationTable(organizationId, "journal_entries");
            case "chart_of_accounts" -> repository.countOrganizationTable(organizationId, "accounts");
            case "subscriptions" -> repository.countOrganizationTable(organizationId, "subscriptions");
            default -> 0L;
        };
    }

    private void writeDomain(JsonGenerator generator, String domain, Long organizationId) throws IOException {
        switch (domain) {
            case "organization" -> generator.writeObjectField("organization",
                    repository.findOrganization(organizationId));
            case "users" -> writeArray(generator, "users",
                    (offset) -> repository.pageUsers(organizationId, CHUNK_SIZE, offset), null);
            case "roles" -> writeRoles(generator, organizationId);
            case "customers" -> writeArray(generator, "customers",
                    (offset) -> repository.pagePartiesByType(organizationId, "CUSTOMER", "customers", CHUNK_SIZE, offset),
                    null);
            case "suppliers" -> writeArray(generator, "suppliers",
                    (offset) -> repository.pagePartiesByType(organizationId, "SUPPLIER", "suppliers", CHUNK_SIZE, offset),
                    null);
            case "stores" -> writeSimpleTable(generator, organizationId, "stores", "stores");
            case "registers" -> writeSimpleTable(generator, organizationId, "registers", "registers");
            case "products" -> writeSimpleTable(generator, organizationId, "products", "products");
            case "price_lists" -> writeSimpleTable(generator, organizationId, "price_lists", "price_lists");
            case "sales" -> writeWithChildren(generator, organizationId, "sales", "sales",
                    "sale_lines", "sale_id", "lines");
            case "payments" -> writeSimpleTable(generator, organizationId, "payments", "payments");
            case "refunds" -> writeSimpleTable(generator, organizationId, "refunds", "refunds");
            case "journal_entries" -> writeWithChildren(generator, organizationId, "journal_entries",
                    "journal_entries", "journal_entry_lines", "journal_entry_id", "lines");
            case "chart_of_accounts" -> writeSimpleTable(generator, organizationId, "chart_of_accounts", "accounts");
            case "subscriptions" -> writeSimpleTable(generator, organizationId, "subscriptions", "subscriptions");
            default -> throw new IllegalArgumentException("Unknown export domain '" + domain + "'");
        }
    }

    private void writeSimpleTable(JsonGenerator generator, Long organizationId,
                                  String domain, String tableName) throws IOException {
        writeArray(generator, domain, (offset) ->
                repository.pageOrganizationTable(organizationId, tableName, CHUNK_SIZE, offset), null);
    }

    /** Roles section with each role's permission codes nested as {@code permissions}. */
    private void writeRoles(JsonGenerator generator, Long organizationId) throws IOException {
        writeArray(generator, "roles", (offset) ->
                        repository.pageRoles(organizationId, CHUNK_SIZE, offset),
                chunk -> {
                    List<Long> roleIds = chunk.stream().map(row -> (Long) row.get("id")).toList();
                    Map<Long, List<String>> permissions = repository.permissionCodesByRole(roleIds);
                    for (Map<String, Object> role : chunk) {
                        role.put("permissions", permissions.getOrDefault(role.get("id"), List.of()));
                    }
                });
    }

    /** Sales / journal entries with their lines nested per parent row. */
    private void writeWithChildren(JsonGenerator generator, Long organizationId, String domain,
                                   String parentTable, String childTable, String foreignKeyColumn,
                                   String childFieldName) throws IOException {
        writeArray(generator, domain, (offset) ->
                        repository.pageOrganizationTable(organizationId, parentTable, CHUNK_SIZE, offset),
                chunk -> {
                    List<Long> parentIds = chunk.stream().map(row -> (Long) row.get("id")).toList();
                    List<Map<String, Object>> children = repository.childLines(
                            childTable, foreignKeyColumn, parentIds);
                    Map<Long, List<Map<String, Object>>> byParent = new LinkedHashMap<>();
                    for (Map<String, Object> child : children) {
                        byParent.computeIfAbsent((Long) child.get(foreignKeyColumn), id -> new ArrayList<>())
                                .add(child);
                    }
                    for (Map<String, Object> parent : chunk) {
                        parent.put(childFieldName, byParent.getOrDefault(parent.get("id"), List.of()));
                    }
                });
    }

    private interface ChunkDecorator {
        void decorate(List<Map<String, Object>> chunk);
    }

    /**
     * Streams one JSON array of {@code CHUNK_SIZE}-row pages; the decorator (optional)
     * attaches nested children to a fetched chunk before it is written.
     */
    private void writeArray(JsonGenerator generator, String fieldName,
                            LongFunction<List<Map<String, Object>>> pageFetcher,
                            ChunkDecorator decorator) throws IOException {
        generator.writeArrayFieldStart(fieldName);
        long offset = 0;
        List<Map<String, Object>> chunk;
        do {
            chunk = pageFetcher.apply(offset);
            if (decorator != null && !chunk.isEmpty()) {
                // Decorators attach nested children to the row maps; copy into mutable
                // maps because repository chunks may be immutable (List.of/Map.of).
                List<Map<String, Object>> mutable = new ArrayList<>(chunk.size());
                for (Map<String, Object> row : chunk) {
                    mutable.add(new LinkedHashMap<>(row));
                }
                chunk = mutable;
                decorator.decorate(chunk);
            }
            for (Map<String, Object> row : chunk) {
                generator.writeObject(row);
            }
            offset += chunk.size();
        } while (chunk.size() == CHUNK_SIZE);
        generator.writeEndArray();
    }

    /** Header record at the top of the export document, documenting the row counts. */
    public record ExportHeader(Long organizationId, OffsetDateTime generatedAt,
                               List<String> domains, Map<String, Long> rowCounts) {
    }
}
