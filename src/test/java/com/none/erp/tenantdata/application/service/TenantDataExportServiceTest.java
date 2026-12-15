package com.none.erp.tenantdata.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.tenantdata.infrastructure.persistence.jooq.JooqTenantDataRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Export service: fixed domain order, the {@code domains} filter (unknown names rejected),
 * organization scoping on every repository call, chunked child attachment (sale lines) and
 * the header record with row counts.
 */
@ExtendWith(MockitoExtension.class)
class TenantDataExportServiceTest {

    private static final Long ORG = 42L;
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Mock private JooqTenantDataRepository repository;

    private TenantDataExportService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(7L, ORG);
        service = new TenantDataExportService(repository, MAPPER);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void domainsFilterKeepsTheCanonicalOrderAndRejectsUnknownNames() {
        assertThat(service.resolveDomains(null)).isEqualTo(TenantDataExportService.ALL_DOMAINS);
        assertThat(service.resolveDomains("customers, sales"))
                .containsExactly("organization", "customers", "sales");
        assertThat(service.resolveDomains("sales,sales, customers"))
                .containsExactly("organization", "sales", "customers");

        assertThatThrownBy(() -> service.resolveDomains("sales, secrets"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown export domain 'secrets'");
        assertThatThrownBy(() -> service.resolveDomains("   "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void exportScopesEveryQueryToTheCallerOrganizationAndDocumentsRowCounts() throws IOException {
        when(repository.countOrganizationTable(ORG, "sales")).thenReturn(1L);
        when(repository.pageOrganizationTable(ORG, "sales", TenantDataExportService.CHUNK_SIZE, 0L))
                .thenReturn(List.of(Map.of("id", 900L, "sale_no", "SL-1", "grand_total", "99.00")));
        when(repository.childLines("sale_lines", "sale_id", List.of(900L)))
                .thenReturn(List.of(Map.of("id", 1L, "sale_id", 900L, "quantity", "2")));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        service.export("sales", out);

        JsonNode document = MAPPER.readTree(out.toString(StandardCharsets.UTF_8));
        assertThat(document.get("header").get("organizationId").asLong()).isEqualTo(ORG);
        assertThat(document.get("header").get("rowCounts").get("sales").asLong()).isEqualTo(1L);
        assertThat(document.get("header").get("domains").toString()).contains("sales");
        JsonNode sales = document.get("sales");
        assertThat(sales).hasSize(1);
        assertThat(sales.get(0).get("sale_no").asText()).isEqualTo("SL-1");
        assertThat(sales.get(0).get("lines")).hasSize(1);
        assertThat(sales.get(0).get("lines").get(0).get("quantity").asText()).isEqualTo("2");
        assertThat(document.has("users")).isFalse();
    }

    @Test
    void exportWithoutFilterStreamsEveryDomainIncludingTheOrganizationRoot() throws IOException {
        when(repository.findOrganization(ORG)).thenReturn(Map.of("id", ORG, "code", "ACME"));
        for (String table : List.of("users", "roles", "stores", "registers", "products",
                "price_lists", "sales", "payments", "refunds", "journal_entries", "accounts",
                "subscriptions")) {
            lenient().when(repository.countOrganizationTable(eq(ORG), eq(table))).thenReturn(0L);
            lenient().when(repository.pageOrganizationTable(eq(ORG), eq(table),
                    eq(TenantDataExportService.CHUNK_SIZE), eq(0L))).thenReturn(List.of());
        }
        lenient().when(repository.countPartiesByType(anyLong(), anyString())).thenReturn(0L);
        lenient().when(repository.pagePartiesByType(anyLong(), anyString(), anyString(),
                eq(TenantDataExportService.CHUNK_SIZE), eq(0L))).thenReturn(List.of());
        lenient().when(repository.pageRoles(eq(ORG), eq(TenantDataExportService.CHUNK_SIZE), eq(0L)))
                .thenReturn(List.of());
        lenient().when(repository.pageUsers(eq(ORG), eq(TenantDataExportService.CHUNK_SIZE), eq(0L)))
                .thenReturn(List.of());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        service.export(null, out);

        JsonNode document = MAPPER.readTree(out.toString(StandardCharsets.UTF_8));
        assertThat(document.get("organization").get("code").asText()).isEqualTo("ACME");
        assertThat(document.get("header").get("rowCounts")).hasSize(
                TenantDataExportService.ALL_DOMAINS.size());
        assertThat(document.get("users")).isEmpty();
    }
}
