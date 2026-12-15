package com.none.erp.report.service;

import com.none.erp.TestcontainersConfiguration;
import com.none.erp.report.domain.Aggregation;
import com.none.erp.report.domain.ReportDefinition;
import com.none.erp.report.domain.ReportResult;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exercises the report engine against a real PostgreSQL database so the jOOQ SQL the query builder
 * generates — GROUP BY, aggregation, and the mandatory {@code organization_id} predicate — is
 * verified for real, not mocked. The critical assertion is tenant isolation: a report run as one
 * organization must never see another organization's rows, and that guarantee lives in generated
 * SQL that unit tests cannot exercise.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ReportEngineIntegrationTest {

    private static final String MARKER = "9990000";

    @Autowired private ReportExecutionService reportExecutionService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long orgA;
    private Long orgB;

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
    }

    @BeforeEach
    void seedTwoTenants() {
        List<Long> orgs = jdbcTemplate.queryForList(
                "SELECT id FROM organizations ORDER BY id LIMIT 2", Long.class);
        Assumptions.assumeTrue(orgs.size() >= 2, "Two organizations must be seeded for tenant-isolation");
        orgA = orgs.get(0);
        orgB = orgs.get(1);

        // Distinct product markers per tenant so we can assert exactly which rows the engine returns.
        insertSales(orgA, Long.parseLong(MARKER + "1"), "100.00");
        insertSales(orgA, Long.parseLong(MARKER + "2"), "50.00");
        insertSales(orgB, Long.parseLong(MARKER + "3"), "999.00");
    }

    @AfterEach
    void cleanUp() {
        CurrentUserContext.clear();
        jdbcTemplate.update("DELETE FROM reporting_sales_by_product WHERE product_id::text LIKE ?", MARKER + "%");
    }

    @Test
    void reportRunAsOneTenantNeverReturnsAnotherTenantsRows() {
        CurrentUserContext.set(1L, orgA, List.of("ORG_ADMIN"));

        ReportDefinition definition = ReportDefinition.builder("sales_by_product")
                .dimension("product_id")
                .measure("net_amount", Aggregation.SUM)
                .pagination(0, 100)
                .build();

        ReportResult result = reportExecutionService.execute(definition);

        // Only org A's two marker products may appear; org B's high-value row must be invisible.
        List<Object> products = result.rows().stream().map(r -> r.get("product_id")).toList();
        assertThat(products).contains(Long.parseLong(MARKER + "1"), Long.parseLong(MARKER + "2"));
        assertThat(products).doesNotContain(Long.parseLong(MARKER + "3"));
    }

    @Test
    void aggregationSumsWithinTenantOnly() {
        CurrentUserContext.set(1L, orgA, List.of("ORG_ADMIN"));

        ReportResult result = reportExecutionService.execute(ReportDefinition.builder("sales_by_product")
                .measure("net_amount", Aggregation.SUM)
                .build());

        // Org A total is 150.00 (100 + 50); org B's 999 must not leak into the aggregate.
        Object sum = result.rows().getFirst().values().values().iterator().next();
        assertThat(new java.math.BigDecimal(sum.toString())).isEqualByComparingTo("150.00");
    }

    private void insertSales(Long organizationId, Long productId, String netAmount) {
        jdbcTemplate.update("""
                INSERT INTO reporting_sales_by_product
                    (organization_id, store_id, business_date, product_id, product_unit_id,
                     quantity, net_amount, tax_amount, cost_amount, margin_amount)
                VALUES (?, NULL, CURRENT_DATE, ?, NULL, 1, ?, 0, 0, 0)
                """, organizationId, productId, new java.math.BigDecimal(netAmount));
    }
}
